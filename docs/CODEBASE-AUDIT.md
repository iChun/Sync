# Sync-Legacy — Codebase Audit & Test-Confidence Plan

| | |
|---|---|
| **Repository** | `MrFuzzihead/Sync-Legacy` |
| **Branch** | `refactor/codebase-audit` (cut from `main` @ `d88b76f`) |
| **Target** | Minecraft 1.7.10, Forge 10.13.4.1614, GTNH RetroFuturaGradle, Java 8 bytecode via Jabel |
| **Production size** | 7,210 LOC / 39 files (client 3,004 LOG / 13 files; common+api 4,206 LOC / 26 files) |
| **Test size** | 5,725 LOC / 26 classes / 256 `@Test` methods + 584 LOC in-game test mod |
| **Baseline (pre-implementation)** | `./gradlew test jacocoTestReport` → **BUILD SUCCESSFUL**; **60.0 % line / 44.0 % branch**, 256 tests. After batch 22: **99.8 % line / 99.1 % branch**, 928 unit tests, 97 in-game checks (4 tick-driven scenarios); PIT 1.7.4 on four classes kills 136/142 mutants (6 equivalent). |
| **Audit date** | 2025-12-13 |

### How this audit was produced

Five parallel analysis runs covered correctness, performance/client, refactoring/dead code, architecture/API/compatibility,
and test strategy. The correctness sweep was completed by hand afterwards (the dedicated bug-finding run was
interrupted), and every finding in §1 and §2 below was re-read against the cited source before being recorded. Where a
finding depends on framework behavior (FML 1.7.10, iChunUtil), the resolved dependency bytecode was inspected.

**Verification legend**

- ✅ **verified** — read in the cited source (and, for framework claims, in the resolved dependency bytecode).
- ⚠️ **needs runtime confirmation** — sound reasoning from the code, but the exact in-game symptom depends on FML/Minecraft behavior.
- 🤖 **agent-reported** — from the parallel runs; consistent with the surrounding code, not independently re-traced line by line.

---

## 0. Executive summary

### 0.1 The ten things that matter most

| # | Finding | Severity | Effort | Status |
|---|---|---|---|---|
| 1 | **SEC-1** `PacketUpdatePlayerOnZoomFinish` teleports the player to client-supplied coordinates with no validation — arbitrary teleport / protection bypass | Critical | S | ✅ Batch 1 |
| 2 | **SEC-2** `PacketSession` runs its `readFrom` on the receiving side and writes attacker-chosen values into the global `Sync.config` session; any client can rewrite server gameplay rules | Critical | S | ✅ Batch 1 |
| 3 | **BUG-1** `writeToNBT` blanks the stored owner and inventory while `canSavePlayer > 0` — an autosave in that 3-second window permanently destroys a backup shell | High | S | ✅ Batch 1 |
| 4 | **PERF-1** `PacketShellState.handleClient` never de-duplicates (class has no `equals`), so the client shell list grows without bound and re-renders duplicates every frame | High | S | ✅ Batch 1 |
| 5 | **BUG-2** The radial-menu filter removes the same index twice; with the origin shell at the last index this throws `IndexOutOfBoundsException` from the render tick | High | S | ✅ Batch 1 |
| 6 | **SEC-3** The server never enforces `allowCrossDimensional`, the End restriction, or proximity on a manual sync — all of it is client-side policy | High | S | ✅ Batch 2 |
| 7 | **ARCH-1** Waila and AE2 IMC payloads still name the pre-port packages (`sync.client.…`, `sync.common.…`), so both integrations are dead | High | S | ✅ Batch 1 |
| 8 | **ARCH-2** The README-documented treadmill IMC targets `"Sync"` while the modid is `"sync"`; FML IMC is case-sensitive, so third-party registration never arrives | High | S | ✅ Batch 1 |
| 9 | **BUG-3** All packet handlers execute on the netty thread (iChunUtil has no main-thread hop) and mutate tile entities, players and world state from there | High | M | ✅ Batch 3 |
| 10 | **PERF-2** `ShellHandler.isShellAlreadyRegistered` is an O(S) multimap scan called every tick per block, and every treadmill runs an entity AABB query per tick even when idle | Medium‑High | S/M | ✅ Batch 2 (registry half; treadmill AABB still open) |

### 0.2 What is actually healthy (do not "fix" these)

- **The shell registry and packet codecs are genuinely well covered** — `common/shell` is at 98.8 % line / 97.9 % branch, `common/item` 93.2 %, `api` 100 %, `common/packet` 73.8 % line. All ten codecs round-trip; `PacketSyncRequest.execute` has 14 tests.
- **No TODO/FIXME/HACK and no commented-out code anywhere in `src`**, no unused imports (546 imports checked), no orphan textures, and every `en_US` key has a live producer.
- **The NBT schema is small and additive-friendly** (`boolean`/`string`/`tag` fields only), so a `WorldSavedData` can be added later without a migration.
- **The save format identifiers are stable** (`Sync_TEShellConstructor/Storage/Treadmill`, one block name + metadata 0/1/2) and worth freezing behind constants with a "do not rename" comment.
- **The unit-test harness is real**, not decorative: Java 8 toolchain pinned to match bytecode, `mockito-inline` for final/static mocking, JaCoCo wired into `check`, and a dedicated game-test mod that never ships.

### 0.3 The honest headline about test confidence

The suite is not thin — it is **unevenly deep**. 92 % of the uncovered lines are worth closing and **69 % of them need no game at all**. Two problems dominate:

1. The tests pin *getters and codecs* but not the two state machines that implement the product: the **resync tick loop** (`resyncPlayer` 60/40/30/25/0/−10) and **shell storage occupancy**. `TileEntityShellStorage.updateEntity` is at 0 %; no test ever drives `resyncPlayer`.
2. The in-game harness is a **synchronous smoke test**. `ServerGameTests` runs entirely inside `FMLServerStartedEvent` with no tick in between and no player in the world, so nothing time-dependent — construction progress, treadmill power, death → resync, chunk tickets, save/restart — has ever executed in a real server.

§7 turns that into an executable plan; §8 sequences it.

---

## Implementation log

Status is updated after each batch is implemented and verified with `./gradlew spotlessCheck check` (tests + coverage
floor + checkstyle). Baseline before any change: **256 tests, 60.0 % line / 44.0 % branch**.

| Batch | Items | State | Verification | Coverage after |
|---|---|---|---|---|
| 1 | SEC-1, SEC-2, BUG-1, BUG-2, BUG-9, BUG-10, PERF-1, REF-8, ARCH-1, ARCH-2, ARCH-5 (validation half) | ✅ complete | `spotlessCheck`, `check`, 289 tests | 62.4 % line / 47.2 % branch |
| 2 | SEC-3, BUG-4, BUG-5, BUG-6, BUG-7, BUG-8, BUG-11, BUG-12, PERF-2, PERF-3 | ✅ complete | `spotlessCheck`, `check`, 325 tests | 64.2 % line / 49.3 % branch |
| 3 | BUG-3, REF-1, REF-2, REF-3, REF-4, REF-5, REF-6, REF-16, REF-23 | ✅ complete | `spotlessCheck`, `check`, 335 tests | 64.6 % line / 49.6 % branch |
| 4 | Resync/storage state-machine unit tests, harness upgrade (property-driven floors, per-package rules, `gameTestVerify`, timeout, artifacts), lang/metadata tests, in-game save-window checks | ✅ complete | `spotlessCheck`, `check`, `gameTestServer` (49/49) | 70.6 % line / 54.3 % branch; 362 unit tests |
| 5 | PERF-4, PERF-5, REF-17, REF-18, client-handler coverage, equip-preview coverage moved in-game | ✅ complete | `spotlessCheck`, `check`, `gameTestServer` (56/56) | 72.0 % line / 56.1 % branch; 379 unit tests |
| 6 | M1 PERF-6 ✅ · M2 REF-7/REF-12 ✅ · M3 REF-9 ✅ · M4 REF-14/15 ✅ · M5 block coverage ✅ · M6 gameTest step queue ✅ | ✅ complete | `spotlessCheck`, `check` (407 tests), `gameTestServer` (79/79) | 77.8 % line / 61.0 % branch |
| 7 | BUG-12/13/14, PERF-9/10, ARCH-3/4/5, FEAT-2/5, Sync lifecycle coverage | ✅ complete | `spotlessCheck`, `check` (436 tests), `gameTestServer` (79/79) | 80.4 % line / 63.2 % branch |
| 8 | BUG-15, ARCH-7/8/10 (Waila half), ARCH-13/15, PERF-8 (caching), PERF-19, REF-20, wire-id and RF coverage | ✅ complete | `spotlessCheck`, `check` (453 tests), `gameTestServer` (79/79) | 81.4 % line / 64.2 % branch |
| 9 | Reflection/AT/ASM consolidation into mixins; client skin accessor; reflection policy test | ✅ complete | `spotlessCheck`, `check` (457 tests), `gameTestServer` (79/79) | 81.4 % line / 64.2 % branch (mixins excluded) |
| 10 | ARCH-10 (Morph), FEAT-8, REF-13 (codec purity), REF-21, REF-24, constructor/storage/WAILA coverage sweep | ✅ complete | `spotlessCheck`, `check` (479 tests), `gameTestServer` (79/79) | 82.8 % line / 67.9 % branch |
| 11 | ARCH-6/FEAT-1 persistent shell registry, ARCH-16, FEAT-4, packet codec property/fuzz sweep, block/TE branch sweep | ✅ complete | `spotlessCheck`, `check` (531 tests), `gameTestServer` (86/86) | 84.3 % line / 69.4 % branch |
| 12 | ARCH-6 respawn fallback (restore persisted shells from unloaded chunks), FEAT-3 config options (dimension blacklist, treadmill blacklist, keep inventory), packet client-handler tests, `Sync.preLoad`/`load` coverage, gameTest registry persistence | ✅ complete | `spotlessCheck`, `check` (564 tests), `gameTestServer` (94/94) | 87.8 % line / 71.0 % branch |
| 13 | ARCH-9 full session-config sync, ARCH-14 dependency scope, FEAT-6 locale cleanup + translations, golden NBT corpus + absent/unknown-key tests, block/item/Waila/radial branch sweeps | ✅ complete | `spotlessCheck`, `check` (670 tests), `gameTestServer` (94/94) | 90.5 % line / 80.2 % branch |
| 14 | REF-11 shared energy base, PERF-8 roster packet batching, REF-10 shell lookup helpers, core/shell/api/Sync branch sweeps | ✅ complete | `spotlessCheck`, `check` (741 tests), `gameTestServer` (94/94) | 93.1 % line / 86.4 % branch |
| 15 | REF-10 full block→TE logic move, REF-13 packet position helpers, tileentity branch sweeps, packet/MorphCompat/leftover sweeps | ✅ complete | `spotlessCheck`, `check` (837 tests), `gameTestServer` (94/94) | 99.2 % line / 97.7 % branch |
| 16 | FEAT-7 radial UX, FEAT-9 destination warnings, PERF-18 particle throttle, REF-22 documented asymmetry, README config/requirements, leftover branch sweep | ✅ complete | `spotlessCheck`, `check` (858 tests), `gameTestServer` (94/94) | 99.4 % line / 98.4 % branch |
| 17 | PERF-7 radial cache, PERF-13/15/16/17 client model/cache refactors, PIT 1.7.4 task + survivor killing, Sync recipe seam | ✅ complete | `spotlessCheck`, `check` (884 tests), `gameTestServer` (94/94), `pitestAll` (136/142) | 99.7 % line / 98.7 % branch |
| 18 | FEAT-9 two-step confirmation flow, PERF-11/12 radial hoists + batched home icons, cross-dimension inventory bit-equality test, final branch sweep | ✅ complete | `spotlessCheck`, `check` (916 tests), `gameTestServer` (94/94) | 99.8 % line / 99.1 % branch |
| 19 | `Sync` moved to the root package `com.mrfuzzihead.sync`, `Constants` for mod id/name, FML default remote-version handshake | ✅ complete | `spotlessCheck`, `check` (919 tests), `gameTestServer` (94/94) | 99.8 % line / 98.9 % branch |
| 20 | README overhaul with badges, `Constants` moved to `common`, LGPL-3.0 jar packaging audit | ✅ complete | `spotlessCheck`, `check` (919 tests), `gameTestServer` (94/94), jar contents verified | 99.8 % line / 99.1 % branch |
| 21 | Client runtime fixes: FML dependency metadata/load-order crash, keybind registration phase, legacy skin download removal | ✅ complete | `spotlessCheck`, `check` (922 tests), `gameTestServer` (94/94), manual `runClient` smoke | 99.8 % line / 99.1 % branch |
| 22 | Shell-frame Z-fighting fix (keep backface culling), optional-mod integration tests with real Morph/CoFH/WAILA jars | ✅ complete | `spotlessCheck`, `check` (928 tests), `gameTestServer` (97/97) | 99.8 % line / 99.1 % branch |


### Batch 1 — what actually changed

| Item | Change | Tests |
|---|---|---|
| SEC-1 | `PacketUpdatePlayerOnZoomFinish.execute` now rejects anything but an `EntityPlayerMP`, requires an entry in `ShellHandler.syncInProgress`, and takes the arrival position from the origin shell recorded at request time. **The packet fields are retained unchanged for wire compatibility and deliberately ignored.** Unsolicited packets are a complete no-op. | +5 in `PacketUpdatePlayerOnZoomFinishTest` |
| SEC-2 | `PacketSession.readFrom` always drains the four ints but applies them only when `side == Side.CLIENT`; `execute` only remaps the recipe on the client. Wire format untouched. | +3 in `PacketSessionTest` |
| BUG-1 | `TileEntityDualVertical.writeToNBT` always persists the real `playerName`/`playerNBT`; `TileEntityShellStorage.writeToNBT` always persists `syncing`. A save inside the 60-tick sync window can no longer erase a shell. | 2 rewritten, +1 round-trip |
| BUG-9 | `writeShellStateData` writes the inventory tag only for non-constructors, matching `PacketShellState.readFrom`; constructor payloads are now fully consumed. | 1 rewritten |
| PERF-1 | New `PacketShellState.upsertShell(List, ShellState)` replaces the always-false `contains()` loop: one comparison pass, in-place replacement, reused preview entity. | +3 in `PacketShellStateUpsertTest` |
| BUG-2 + REF-8 | New `client/core/RadialMenuSelection` (pure, no MC/GL) owns the visibility policy, angle math and hit-testing; both duplicated call sites now use it and the double `remove(i)` is gone. | +11 in `RadialMenuSelectionTest` |
| ARCH-1 | Waila payload is now `com.mrfuzzihead.sync.client.HUDHandlerSync.callbackRegister`; both AE2 payloads are generated from `Class.getName()` so a future repackage cannot go stale. | `SyncMetadataTest` resolves both |
| ARCH-2 / BUG-10 | README targets `"sync"` with an explicit case-sensitivity note; `@Instance("sync")`; `MOD_ID` constant added. | `SyncMetadataTest` |
| ARCH-5 (part) | `Sync.registerTreadmillEntity` validates null/empty names, negative power, player classes and non-`EntityLiving` classes, and keeps sender attribution in the IMC path. | +5 in `SyncMetadataTest` |

Deviations recorded for review: SEC-1 was implemented as *server-authoritative position with the fields retained*
rather than removing the wire fields, to avoid a protocol change while still eliminating the exploit. `ARCH-5` is
only half done — the typed `SyncAPI` (ARCH-4) and the subclass-aware map lookup are still open.

### Batch 2 — what actually changed

| Item | Change | Tests |
|---|---|---|
| SEC-3 | `PacketSyncRequest.execute` now resolves top halves to their pair, requires an `EntityPlayerMP`, requires a storage origin, requires `player.dimension == dimID`, requires `getDistanceSq(...) <= 1.0`, rejects self-sync, and enforces `allowCrossDimensional` (including the End rule) before any state is written. | +11 in `PacketSyncRequestTest` |
| BUG-4 | `onLivingDeath` cancels the death when a shell is queued (guarded by `event.isCancelable()`), and `onPlayerDrops` cancels drops while `isDeathSyncing` or a sync is in progress. Verified in the patched `EntityPlayer.onDeath`: the hook returns before `dropAllItems`, so the dying body no longer drops the inventory that the shell snapshot restores. | +4 in `EventHandlerTest` |
| BUG-5 | New `TileEntityDualVertical.withKeepInventoryDisabled(World, Runnable)` restores the gamerule in `finally`; the snapshot now runs inside it. | +3 in `TileEntityDualVerticalTest` |
| BUG-6 | New `BlockDualVertical.withDamageType(String, Runnable)` restores `DamageSource.outOfWorld.damageType` in `finally`; both damage sites use it. | +1 in `BlockDualVerticalTest` |
| BUG-7 | `TileEntityTreadmill.tryLatch` requires `EntityLiving` + a registered class; `powerOutput()` is null-safe for unregistered classes. | +2 in `TileEntityTreadmillTest` |
| BUG-8 + PERF-3 | `addShellAsChunkloader` returns before `requestTicket` when chunk loading is disabled (reflection hack deleted), never caches a null ticket, logs the quota miss, and `isAlreadyChunkLoaded` requires a live ticket. | +3 in `ChunkLoadHandlerTest` |
| BUG-11 | Comparator signal is computed with `Math.max(1, requirement / 15)` and clamped to `[0, 15]`. | +2 in `BlockDualVerticalTest` |
| BUG-12 | New `TileEntityTreadmill.rfPerTick(power, ratio)` returns 0 for a non-positive ratio instead of saturating to `Integer.MAX_VALUE`. (The config minimum is still 0; the use site is now safe.) | +2 in `TileEntityTreadmillTest` |
| PERF-2 | `ShellHandler` keeps an identity-based `registeredShells` set next to the multimap, so the per-tick "already registered" check is O(1) instead of a full multimap scan; `ShellHandler.clear()` drops all three registries on server stop. | +4 in `ShellHandlerTest` |

**Correction to this audit's own advice (important for future work):** in 1.7.10 a `@Cancelable` event only
reports `isCancelable() == true` after FML's event transformer has rewritten the class, which happens inside the
LaunchClassLoader. In a plain-JVM unit test the raw event throws
`IllegalArgumentException: Attempted to cancel a uncancelable event`. Both cancellation sites are therefore guarded
with `event.isCancelable()`, and the tests use a small subclass that reports cancelable explicitly. Never call
`setCanceled` unguarded in code that may also run outside a Forge launch.

### Batch 3 — what actually changed

| Item | Change | Tests |
|---|---|---|
| BUG-3 | New `common/core/ServerTaskQueue` (a `ConcurrentLinkedQueue` drained at `ServerTickEvent` START, FIFO, per-task `Throwable` isolation, re-entry guard). `PacketSyncRequest` and `PacketUpdatePlayerOnZoomFinish` enqueue their body, so world writes happen on the server thread. `ServerTaskQueue.clear()` runs on server stop. | +5 `ServerTaskQueueTest`, +1 `EventHandlerTest`, +2 per packet suite, 27 `drain()` insertions |
| REF-1 | Deleted unused `TileEntityDualVertical.animationTime`. | existing suite |
| REF-2 | Deleted unused `ModelShellStorage.renderPlayer` and its `Minecraft` import. | existing suite |
| REF-3 | Deleted four dead write-only local blocks in `ModelPixel`; pixel geometry verified unchanged by diff. | existing suite |
| REF-4 | Deleted the empty `Sync.serverAboutToStart` handler and its import. | existing suite |
| REF-5 | Deleted the duplicate `TileEntityShellConstructor.setup` override. | existing suite |
| REF-6 | Deleted two redundant `resync = true` assignments (the base already sets it). | existing `readFromNBT` tests |
| REF-16 | Renamed the decompiler locals in `BlockDualVertical.breakBlock` (`var28`/`var29`/`var30…` → `channels`/`packet`/coordinates); packet type, dimension and 64-block radius unchanged. | existing `breakBlock` tests |
| REF-23 | `ModelTreadmill.foorFront` → `footFront` (8 references). | existing suite |

**Design note for BUG-3:** 1.7.10 has no `MinecraftServer.addScheduledTask` / `func_152344_a` /
`isCallingFromMinecraftThread` (verified in the patched sources), so a tick-drained queue is the only supported hop.
The queue adds at most one tick of latency to a sync request, which the client's 60-tick zoom absorbs.

### Batch 4 — coverage and harness (what actually changed)

| Item | Change | Verification |
|---|---|---|
| Resync state machine | New `TileEntityDualVerticalResyncTest` (10 tests) drives every `resyncPlayer` boundary: 60 same-dimension/different-dimension/dead/offline, 40 door, 30 snapshot, 25 marker, 0 unregister, −10 occupied, and the 1→0 countdown. | `common.tileentity` line coverage 53 % → 73 % |
| Storage occupancy | `TileEntityShellStorageTest` +7 tests: occupant walked away / stepped outside / still inside, register on power, deregister on redstone cut, top-half mirror, vacating completion. | same |
| Harness floors | Floors moved to `gradle.properties` (`sync.coverage.min.line=0.66`, `.branch=0.50`, raised after this batch) and per-package rules added for `tileentity`, `packet`, `core`, `block`, `shell`. | `check` enforces them |
| gameTest harness | `gameTestServer` gained a 25-minute timeout, a `gameTestVerify` task that reads `run/server/logs/*.log` and fails the build without `SYNC_GAMETEST_OK`, and `copyGameTestLogs` staging `build/gametest-artifacts`. Both are configuration-cache safe. The workflow now runs one Gradle task and uploads the artifact directory. | `./gradlew gameTestServer` → 49/49, `SYNC_GAMETEST_OK`, BUILD SUCCESSFUL |
| In-game save-window guard | `ServerGameTests` now writes the storage NBT with `canSavePlayer = 30` and asserts the owner and inventory still survive the reload — the in-game regression guard for BUG-1. | 49/49 checks (was 47) |
| Static resources | New `LangFileTest` (key presence, duplicate keys, placeholder-count parity, stray `%`, command-key pairing) and `MetadataTest` (processed `mcmod.info` modid/version/mcversion/authors). | +11 tests |

**Known test gap recorded by the new lang test (since resolved under FEAT-6):** the 13 stub locales (`da_DK`,
`es_AR`, `et_EE`, `fi_FI`, `fr_FR`, `hr_HR`, `nb_NO`, `nl_NL`, `pl_PL`, `pt_BR`, `uk_UA`, `zh_CN`, `zh_TW`) were
deleted, and `de_DE`, `es_ES`, `ko_KR` and `ru_RU` were brought to exact key parity with `en_US`; the test now
enforces full key-set parity.

### Batch 5 — hot paths, constants, generics, client handlers

| Item | Change | Verification |
|---|---|---|
| PERF-4 | Idle treadmills scan for a mob every 4th tick (`IDLE_SCAN_INTERVAL`); a latched treadmill still scans every tick, and a latch/unlatch re-arms the counter so the next tick scans. The scan body was extracted to `scanForEntities()` with no behaviour change. | +3 in `TileEntityTreadmillTest` pinning the cadence and the reset |
| PERF-5 | `powerAmount()` caches only the 3×3 neighbour treadmill lookup, rebuilt when `getTotalWorldTime()` changes; `powerOutput()` is still summed live, so power values are bit-identical. | +5 in `TileEntityDualVerticalPowerTest` (8 lookups per tick, refresh on tick change, live output) |
| REF-17 | `META_SHELL_CONSTRUCTOR/STORAGE/TREADMILL` constants replace the `0/1/2` literals in the block, item, renderer and recipes; values frozen with a "do not renumber" comment. | `metadataConstantsAreFrozen`, `createTileEntityMapsEachConstantToItsType` |
| REF-18 | `ShellState implements Comparable<ShellState>`; `ChunkLoadHandler` uses `ImmutableSet<ChunkCoordIntPair>` and drops the cast. | `ShellStateTest` ordering assertions kept |
| Client handlers | Tests for `onClientConnect`, `onMouseEvent` (accumulate/clamp/cancel) and `onRenderGameOverlayPre`. Events are mocked and their final fields injected reflectively, because FML's event transformer does not run in a unit test. | +6 in `EventHandlerTest` |
| Equip preview | **Moved to the game harness**: `Items` and `Item.itemRegistry` are populated only by the game bootstrap (which NPEs headless), so the preview round trip is now a gameTest check (`generateShowableEquipTags` + `addShowableEquipToPlayer` with a `FakePlayer`). The abandoned unit test was deleted rather than left disabled. | 56/56 in-game checks (was 49) |

**Deliberately deferred in this batch:** `REF-7` (model extraction), `REF-12` (pixel-builder dedupe) and `REF-20…REF-22`
(renames) have no automated way to prove visual equivalence today; `REF-9/REF-10` are L-sized structural changes;
`PERF-6` needs the description-packet split and belongs with them. They are batch 6.

### Batch 6 — milestone log

| Milestone | State | Verification |
|---|---|---|
| M1 — PERF-6 description-packet split | ✅ complete | `check` (390 tests), `gameTestServer` 63/63 |
| M2 — REF-7/REF-12 model extraction with golden equivalence | ✅ complete | golden hashes unchanged (41/52/17/864 renderers) |
| M3 — REF-9 resync sequence naming | ✅ complete | 10 existing resync assertions untouched, +1 timeline test |
| M4 — REF-14/REF-15 facing/block-update helpers | ✅ complete | 20 yaw sites + 8 pair sites + 8 notify sites; 394 tests |
| M5 — block death-path coverage | ✅ complete | `common.block` 46.0 % → 78.7 % line / 52.7 % branch |
| M6 — in-game tick step runner | ✅ complete | 4 scenarios, 79/79 checks, ~5 s of ticks |

#### M1 — description-packet split (PERF-6) ✅

| Item | Change | Verification |
|---|---|---|
| Slim description tag | `getDescriptionPacket()` now builds a `createDescriptionTag()` payload from `writeSyncedData()` (top, face, vacating, isHomeUnit, playerName, name, rfIntake plus subclass fields) and only adds `playerNBT` when `needsPlayerNbtOnClient()` is true. `writeToNBT` still writes the full tag for disk. | 4 base tests, 1 constructor test, 2 storage tests |
| Syncing exception | `TileEntityShellStorage.needsPlayerNbtOnClient()` returns `syncing`, because the entering-player animation renders the restored snapshot's held item and armour from it. An idle storage ships no inventory; a syncing one does. | `descriptionTagCarriesTheInventoryWhileSyncing` |
| Base keys kept | The slim tag still includes `id` and `x/y/z`, because the client rebuilds the tile entity with `TileEntity.createAndLoadEntity` and `readFromNBT` restores its coordinates from them. | `descriptionTagKeepsTheBaseKeysTheClientRebuildsFrom`, in-game reload check |
| Mapping-safe accessor | The payload is exposed as `public NBTTagCompound createDescriptionTag()`; tests no longer cast the packet and call `func_148857_g`, whose name differs between the compile classpath and the dev-server runtime mapping (a `NoSuchMethodError` in the first game run). | 63/63 in-game checks |
| Harness fix | `gameTestVerify` now scans only the current run's `latest.log` and `*-latest.log`; FML rotates the previous run into `fml-server-N.log`, which previously failed the build on a stale `SYNC_GAMETEST_FAILED`. | `gameTestServer` green twice in a row |

**Correction found during M1:** the first slim-tag implementation dropped `super.writeToNBT`, which silently removed `x/y/z` and `id`;
the client would have rebuilt every shell at (0,0,0) and `createAndLoadEntity` would have failed. The unit and in-game
checks now pin those keys explicitly.

#### M2 — model extraction with golden equivalence (REF-7, REF-12) ✅

| Item | Change | Verification |
|---|---|---|
| `ModelShellBase` | Owns the shared frame renderers (18 stanzas), `setRotation`, `buildFrame()` and `renderDoors()` that both shell models carried as identical copies. Subclass-specific fields (e.g. `backWall`) stay in the subclass. | Golden hashes for `ModelShellConstructor` and `ModelShellStorage` unchanged (41 and 52 renderers) |
| `ModelPixel` | Four pixel-builder loops collapse into `buildPixels(sizeX, sizeY, sizeZ, out, mirror)`; slot formula, texture ternaries, mirror flag and texture offsets unchanged. | Golden hash unchanged (864 renderers/boxes) |
| Oracle | `ModelStructureDump` flattens every renderer public field, box corner and quad texture coordinate, sorts the renderer lines and hashes them; goldens were generated from the pre-refactor code. | `ModelStructureGoldenTest` (4 tests) |

#### M3 — resync timeline named (REF-9) ✅

`RESYNC_START/ARRIVE/DOOR/SNAPSHOT/MARKER/DONE/ABORT` replace the bare `120/60/40/30/25/0/-10` in
`TileEntityDualVertical`, `PacketSyncRequest` and `EventHandler`; each boundary body moved verbatim into
`onResyncArrive/Door/Snapshot/Marker/Done/Abort`. The `canSavePlayer = 60` cooldown and the storage
`occupationTime = 40` were deliberately left numeric because they are different counters. All 10 existing resync
assertions are unchanged; `resyncTimelineConstantsMatchTheDocumentedSequence` pins the values.

#### M4 — facing and block-update helpers (REF-14, REF-15) ✅

| Item | Change | Verification |
|---|---|---|
| Yaw | `TileEntityDualVertical.facingYaw(int)` is the single source of `(face - 2) * 90.0F`; `getFacingYaw()` on the dual-vertical and treadmill TEs delegate. All 20 raw sites now call it (packets use the static form). | `facingYawMatchesThePlacementFaces` (faces 0-3) |
| Pair update | `markPairForUpdate(TileEntityDualVertical)` / `markPairForUpdate(World, x, y, z, top)` replace the eight `(x,y,z)` + `(x,y+1,z)` pairs; the partner is `y-1` for a top half instead of always `y+1`. | `markPairForUpdateMarksBothHalves`; every existing `markBlockForUpdate` count assertion unchanged |
| State notify | `notifyBlockUpdate()` replaces the eight `func_147453_f` blocks. | `notifyBlockUpdateNotifiesTheBlockState`; existing shell suites unchanged |

**Mockito constraint found during M4:** a helper called on a *mocked* tile entity is stubbed, so its world writes never
happen. The call sites that hold mocks in the tests (`ShellHandler`, `PacketSyncRequest`, `EventHandler`) therefore
use the static forms, while real instances use the delegating instance methods. That kept every existing
`markBlockForUpdate` assertion intact instead of rewriting them.

#### M5 — block death-path coverage ✅

New `BlockDualVerticalInteractionTest` (12 tests) covers the paths the geometry suite did not:

| Path | Tests |
|---|---|
| Enter a powered storage | `collidingWithAPoweredStorageEntersIt` (packet, seat, owner, both updates), `collidingWithTheTopHalfEntersThroughTheBottomHalf` |
| Entry gates | `enteringAStorageIsBlockedByEachGate` — unpowered, syncing, unsettled resync and out-of-radius, each asserting no packet and no occupancy |
| Shell constructor | `samplingAConstructorNamesTheShellAndHurtsThePlayer` (damage type restored), `aCreativeOwnerCanFinishAConstructor`, `aSecondPlayerCannotSampleSomeoneElsesConstructor` |
| Storage items | `aNameTagRenamesAStorage`, `aBedTogglesTheHomeFlag` |
| Breaking a half | `breakingAConstructorDropsOnePlacerAndWarnsOtherPlayers` (one drop, correct metadata, setBlockToAir on the partner and the broken half, chat warning), `creativePlayersDoNotGetAPlacerDrop`, `breakingDuringTheSyncWindowKillsTheSyncingPlayer` |

`common.block` moved from **46.0 % line / 32.8 % branch** to **78.7 % / 52.7 %**; floors ratcheted to `0.60` line and a
new `0.42` branch rule.

**Deferred within M5:** the `breakBlock` shell-death `FakePlayer` inventory dump cannot be unit-tested —
`new FakePlayer(...)` constructs `ContainerPlayer`, which triggers `CraftingManager`, which has no items in a plain JVM
(`ExceptionInInitializerError`). That path moves to the in-game harness (M6). The sync-fail kill is covered.

#### M6 — tick-driven in-game scenarios ✅

`ScenarioRunner` advances on `TickEvent.ServerTickEvent` (Phase.END) with fixed scenario ticks, a 400-tick budget per
scenario and a per-scenario summary line. `GameTestMod` runs the existing synchronous checks first, starts the runner
only when the baseline is green, and exits the JVM after the runner finishes. The four scenarios:

| Scenario | Ticks | Assertions |
|---|---|---|
| Treadmill and pig | 80 | the idle scan latches a real `EntityPig`, the latched treadmill reports power, and an adjacent constructor's `constructionProgress` advances |
| Death resync countdown | 140 | arming a registered shell with `RESYNC_START` (what the death handler does) counts down to `RESYNC_DONE`, unregisters the body and clears the in-progress marker |
| Chunk save, unload and reload | 3 | a far constructor is saved, its chunk is unloaded (after releasing the chunk ticket the constructor requested) and reloaded from disk; owner, name and progress survive |
| Break a syncing storage | 2 | `breakBlock` on a wired, powered, syncing storage runs the `FakePlayer` inventory dump: the stored diamond is spawned as an item and the partner half is cleared |

**Problems found while wiring M6 (all fixed):**
- The FML event bus generates its handler in `cpw.mods.fml.common.eventhandler`, so `ScenarioRunner` had to be **public**
  (`IllegalAccessError` otherwise).
- A named constructor registers itself as a chunk loader, which force-loaded the far chunk and made the unload check
  vacuous; the scenario now releases the ticket (`ChunkLoadHandler.removeShellAsChunkloader`) before saving.
- `World.func_147480_a` (destroy) is not the dump path with a null player; the scenario calls `breakBlock` directly so
  the live tile entity is present.
- Manual block placement skips `ItemSyncBlockPlacer`'s `setup()`, so the halves needed explicit `pair`/`top` wiring.
- The scenario storage needed a redstone block next to it, otherwise its own tick deregistered the shell and `reset()`
  cleared `syncing` and the stored inventory before the break.

The harness run now takes about 5 seconds of simulated time on top of the synchronous checks; `gameTestVerify` reads
only the current run's `latest.log` / `*-latest.log` and required `SYNC_GAMETEST_OK` in 79/79 checks.

#### Batch 7 — bugs, server hot paths, API, admin tooling, coverage ✅

| Item | Change | Verification |
|---|---|---|
| BUG-13 | `onNeighborBlockChange`'s floor-removal path now drops one placer (correct metadata, 10-tick pickup delay) and clears the orphaned top half. | `removingTheFloorDropsOnePlacer`, `removingTheFloorClearsAnOrphanedTopHalf` |
| BUG-14 | `removedByPlayer`/`breakBlock` clear a same-class partner whose `pair` link is stale or missing (2001 effect + `setBlockToAir`), so an orphan cannot linger. | `breakingWithAStalePartnerLinkClearsThePartner`, `...breakBlockWithAStalePartnerLink...` |
| BUG-12 | The `ratioRF` property minimum is 1 (the use site was already clamped). | existing `rfPerTick*` tests |
| PERF-9 | An unowned, unoccupied, non-syncing storage with an empty NBT returns after the top-half mirror, skipping two redstone scans, two power scans and the registration block. | `anEmptyStorageDoesNotPollPower`, `aNamedStorageStillPollsPower` |
| PERF-10 | The 40-tick neighbour notification is gated on `constructionProgress < requirement`; completed shells stop firing six callbacks every two seconds. | `aCompletedConstructorStopsNotifyingNeighbours`, `anUnfinishedConstructorStillNotifiesNeighbours` |
| ARCH-3 | `SyncStartEvent` is `@Cancelable`, carries the target shell/dimension, stores defensive copies and is posted **before** any mutation; a canceled event refreshes the shell list and returns. | 4 tests incl. `canceledSyncStartEventAbortsBeforeAnyStateChange` |
| ARCH-4 / ARCH-5 | New `api/SyncAPI` (`registerTreadmillEntity`, `powerFor`, `isRegistered`, `registry`); the map is typed and `powerFor` walks superclasses, so registering `EntityTameable` covers wolves and ocelots. The string IMC is a thin adapter. | `typedApiRegistersAndResolvesSubclasses`, treadmill subclass test, read-only registry test |
| FEAT-2 / FEAT-5 | `/sync list <player>` prints one diagnostic line per shell (coordinates, dim, type, home, progress, `resyncPlayer`, `canSavePlayer`, `syncing`/`occupied`, chunk ticket); `/sync reset <player>` aborts and unregisters every shell of a player, offline-safe. Permission level 4, translated usage, argument routing fixed. | 7 command tests |
| Coverage | New `SyncLifecycleTest`; `common/Sync` 22 % → 47 % line. The first attempt absorbed a `LinkageError` from `CraftingManager`, which cannot initialize headless; replaced by a clean `applySessionHardMode(Config)` seam. | `check` floors: global 0.78/0.61, block 0.78/0.50, core 0.88, api 0.95, Sync 0.42 |

**Corrections found while wiring batch 7:** `SyncStartEvent` cannot read `worldObj` directly (protected), the packet
test asserted `syncing` on a base tile entity that has no such field, and the typed treadmill map broke a test fixture
that stored it as `Map<Class, Integer>`.

#### Batch 8 — wire ids, metadata, preview cache, Waila rename ✅

| Item | Change | Verification |
|---|---|---|
| BUG-15 | `acceptableRemoteVersions = "*"` with a comment that the wire format, not the version, is the contract. | `acceptableRemoteVersionsIsOpen` |
| ARCH-7 | The packet array order is documented as the wire discriminator and pinned by an ordered assertion. | `packetDiscriminatorOrderIsFrozen` |
| ARCH-8 | `CommonProxy` constants (`BLOCK_NAME`, `ITEM_*`, `TE_*`, `NETWORK_CHANNEL`) replace the registry literals with "do not rename" comments; values unchanged. | `registryNamesAreFrozen`, `networkChannelNameIsFrozen`, existing registration tests |
| ARCH-13/15 | `jitpack.yml` gets a JDK pin and `publishToMavenLocal`; `mcmod.info` declares `requiredMods: ["iChunUtil"]` and `useDependencyInformation: true`. | `jitpackPublishesToMavenLocal`, `mcmodInfoDeclaresTheRequiredMod` |
| PERF-8 (caching) | `TileEntityDualVertical.getShowableEquipTags()` caches the 5-slot preview by NBT identity, invalidated on `setPlayerNBT`/`readFromNBT`/`reset` and after the in-place snapshot mutations; `writeShellStateData` uses it. The repeated inventory deserialisation per packet is gone. | 4 tests incl. cache identity, replacement, explicit invalidation and the packet payload |
| PERF-19 | WAILA uses one static `DecimalFormat`. | existing WAILA tests |
| REF-20 | `HUDHandlerSync` moved to `client/integration/WailaShellProvider`; `Sync.WAILA_REGISTER_PAYLOAD` updated to the new name; `@Optional.Interface(modid = "Waila")` added. | `wailaImcPayloadResolvesToAStaticRegistrationMethod` |
| Coverage | Treadmill RF distribution (reflection), constructor RF-buffer branch, and the packet/registry pins. `common.tileentity` 75.6 → 78.5 line / 61.4 branch; global 81.4 / 64.2. | floors: 0.79/0.62, tileentity 0.76/0.58, packet branch 0.67, core 0.89 |

**Test-fixture note:** the preview tests register one throwaway item through the registry's raw path, because the
headless item registry is empty and every serialized item would otherwise decode to null. The registry is global, so
this is a deliberate, idempotent fixture rather than per-test state.

#### Batch 9 — access transformers, reflection and ASM ✅

Production inventory (`src/main/java`; test sources are covered separately):

| Kind | Location | Use | Disposition |
|---|---|---|---|
| Access transformer | none — `accessTransformersFile =` is empty and there is no `*_at.cfg` | — | nothing to move |
| ASM / coremod transformer | none — `coreModClass =`, no `objectweb.asm`, no `IFMLLoadingPlugin`, no `IClassTransformer` | — | nothing to move |
| Reflection | `client/render/RenderShellDestruction` — `ObfuscationReflectionHelper.getPrivateValue(ThreadDownloadImageData, "bufferedImage")` | reads the downloaded skin image for the destruction re-stitch | **moved** to the mixin accessor `mixins/ThreadDownloadImageDataAccessor` |
| Class lookup, not an encapsulation bypass | `common/Sync.registerTreadmillEntity` — `Class.forName` | resolves the documented IMC `classPath:power` string | exempt and documented; it cannot be a mixin |
| Reflection in tests | ~20 suites plus `ModelStructureDump` | final-field injection, package-private seams, item/registry fixtures | exempt: test-only; `ReflectionPolicyTest` scans only `src/main/java` |

Mixin infrastructure mirrors `MrFuzzihead/FuzziTweaks`: a coremod early-mixin loader, an `IMixins` enum for
declarative phase/side registration, a default config and an early config.

| Piece | Value |
|---|---|
| `gradle.properties` | `usesMixins = true`, `mixinsPackage = mixins` (→ `com.mrfuzzihead.sync.mixins`), `coreModClass = mixins.EarlyMixinsLoader` |
| Loader | `mixins/EarlyMixinsLoader` implements `IFMLLoadingPlugin` + `IEarlyMixinLoader`; `getMixinConfig()` returns `mixins.sync.early.json` and `getMixins()` delegates to `IMixins.getEarlyMixins(Mixins.class, loadedCoreMods)`. All classic transformer hooks return null |
| Registration | `mixins/Mixins` (`IMixins` enum): `MINECRAFT` → `Phase.EARLY` + `addClientMixins("ThreadDownloadImageDataAccessor")` |
| Configs | `mixins.sync.json` (default phase, package `com.mrfuzzihead.sync.mixins`) and `mixins.sync.early.json` (package `com.mrfuzzihead.sync.mixins.early`); both `required`, `minVersion 0.8.5-GTNH`, `refmap mixins.sync.refmap.json`, `compatibilityLevel JAVA_8` |
| Mixin | `mixins/early/ThreadDownloadImageDataAccessor` — interface mixin, `@Mixin(ThreadDownloadImageData.class)`, `@Accessor("bufferedImage")` |
| Refmap | generated and packaged: `com/mrfuzzihead/sync/mixins/early/ThreadDownloadImageDataAccessor.bufferedImage → field_110560_d:Ljava/awt/image/BufferedImage;` |
| Bootstrap | jar manifest: `FMLCorePlugin: com.mrfuzzihead.sync.mixins.EarlyMixinsLoader`, `FMLCorePluginContainsFMLMod: true`, `TweakClass: org.spongepowered.asm.launch.MixinTweaker`, `MixinConfigs: mixins.sync.json` |
| Coverage | `com/mrfuzzihead/sync/mixins/**` excluded from JaCoCo (annotation-processed, not executable) |
| Guard | `ReflectionPolicyTest` — no reflection/ASM tokens in production sources (the loader's `getAccessTransformerClass` null override is the sole exemption), both configs packaged with the right packages, loader hands `Mixins` to GTNHMixins, accessor targets `bufferedImage` |

**Verification:** `./gradlew spotlessCheck check` (457 tests) and `./gradlew gameTestServer` (79/79) pass. GTNHMixins
logs `Not loading the following EARLY mixins: [ThreadDownloadImageDataAccessor]` on the dedicated server, proving the
client gate, and then boots the full game test. The accessor's *application* is client-side only, so it needs one
manual `runClient` look at a shell destruction animation; no headless harness renders entities.

#### Batch 10 — optional-dep guards, WAILA state, codec purity, renames, coverage sweep ✅

| Item | Change | Verification |
|---|---|---|
| ARCH-10 (Morph) | New `common/core/MorphCompat` with `@Optional.Method(modid = "Morph")` wrappers for `hasMorph` and `allowNextPlayerRender`; both `BlockDualVertical` sites and the TESR now call it and keep the `Sync.hasMorphMod` guard. No class-level `morph.api.Api` import, so absence of Morph cannot break class loading. | `morphCompatMethodsAreOptional` (annotation retention is RUNTIME), `blockDualVerticalUsesTheOptionalMorphHelper` |
| FEAT-8 | WAILA storage tooltip gains a toggleable state line: `syncing`/`occupied`/`idle` plus the live `resyncPlayer` tick only while it is positive (a fresh or settled unit no longer shows a meaningless `(0)`); new `sync.showstate` toggle and five `en_US` keys. | 7 `WailaShellProviderTest` tests |
| REF-13 (purity) | `PacketZoomCamera.readFrom` assigns only the packet fields; `execute` applies them to the client tick handler, sets `zoomTimer = 60`, and is inert for the server side or a missing tick handler. Wire format unchanged (22 bytes). | 6 rewritten/added `PacketZoomCameraTest` tests |
| REF-21 | `ItemPlaceholder` → `ItemSyncCore`, `Sync.itemPlaceholder` → `Sync.itemSyncCore`; registry id `Sync_ItemPlaceholder`, unlocalized name `Sync_SyncCore` and lang keys untouched; game-test locals/recipe counter renamed for clarity. | `ItemSyncCoreTest` (unlocalized-name pin), renamed tests |
| REF-24 | `TileEntityShellStorage.prevPlayerName` → `renderedPlayerName` with a javadoc; no NBT key or behaviour change. | existing mirror/reset tests updated |
| Coverage sweep | Constructor door/shell-registration/power-watcher branches (+9 tests), storage occupation-completion branches (+2), WAILA provider tests (7), and the JaCoCo exclusion narrowed: only `client/model`, `client/render`, `client/entity`, `TickHandlerClient` and `ClientProxy` remain excluded, so `RadialMenuSelection` (94 %+) and the WAILA provider (79 %) are now measured. | 479 tests; `common/tileentity` 78.5 → 82.2 line / 67.3 branch; `client.integration` measured at 79.4 / 88.2 |

Floors ratcheted: global 0.81 / 0.66; tileentity 0.80 / 0.65; packet branch 0.69; block 0.79 / 0.52; new
`client.integration` 0.75 / 0.85, `client.core` 0.92 / 0.78, `common.item` 0.90.

**Verification:** `./gradlew spotlessCheck check` (479 tests) and `./gradlew gameTestServer` (79/79,
`SYNC_GAMETEST_OK`). Public identifiers touched: none — the two renames are Java-only.

#### Batch 11 — persistent shell registry, API docs, codec sweep ✅

| Item | Change | Verification |
|---|---|---|
| ARCH-6 / FEAT-1 | New `ShellRegistryData` (`WorldSavedData`, `sync_shells`, format version 1) with one record per owner/block/dimension; `ShellHandler.loadRegistry` installs the overworld's data, `addShell`/`removeShell` upsert/forget records, and `clear()` deliberately leaves the data intact. Loaded on `WorldEvent.Load` (server overworld only) and detached in `Sync.serverStopped`. | 9 `ShellRegistryDataTest`, 8 `ShellHandlerTest` registry tests, in-game checks |
| FEAT-2 extension | `/sync list` now prints persisted shells whose chunk is unloaded (marked `(unloaded)`) and skips duplicates of live shells; `/sync reset` also removes those records, so an offline or unloaded shell can be repaired. | `listShowsPersistedShellsForUnloadedChunks`, `listDoesNotDuplicateALiveShellThatIsAlsoPersisted`, `resetRemovesPersistedRecordsEvenWhenNothingIsLoaded` |
| ARCH-16 | The update checker reports `Tags.VERSION` instead of a hardcoded `4.0.1`. | `updateCheckerReportsTheBuildVersion` |
| FEAT-4 | `api/package-info.java` documents `SyncAPI`/`SyncStartEvent`, and the README points modders at the typed registration call. | `apiPackageIsDocumented` |
| Codec sweep | New `PacketCodecPropertyTest`: byte-length property for all ten packets, deterministic boundary + 200-case fuzz per primitive packet, and a documenting truncated-buffer test. | 531 tests total |
| Branch sweep | Constructor/storage/block base branches: `powerAmount` without a world, render-pass recording, `getBlockType`, `onDataPacket`, storage description tag, spawn-egg latching, comparator fallback, top-half breaking, constructor collision. | `common.block` 80.9 → 84.6 line / 58.6 branch |

**Finding while wiring the registry:** `FMLServerStoppedEvent` is a mod-lifecycle event, not an
`cpw.mods.fml.common.eventhandler.Event`; registering it with `@SubscribeEvent` throws at mod construction. The detach
hook lives in `Sync.serverStopped` (`@Mod.EventHandler`) instead, and only `WorldEvent.Load` is a bus subscription.

Floors ratcheted: global 0.83 / 0.68; tileentity 0.82 / 0.66; block 0.83 / 0.56; `common.core` lowered to 0.87 to keep
slack after the new command/event code. Shell package 97.3 / 86.0 against its 0.97 line floor.

**Verification:** `./gradlew spotlessCheck check` (531 tests) and `./gradlew gameTestServer` (86/86,
`SYNC_GAMETEST_OK`); the in-game run asserts the registry is installed on world load, records a placed shell, survives
an NBT round trip and forgets it on removal.

#### Batch 12 — respawn fallback, pack config options, client-handler and lifecycle coverage ✅

| Item | Change | Verification |
|---|---|---|
| ARCH-6 respawn fallback | `EventHandler.getClosestRespawnShell` now also walks the persisted registry: for each record not matched by a live shell it loads the chunk (only when `chunkExists` is false), re-registers the live unit via `ShellHandler.addShell`, resolves a top-half record to its bottom half, and rejects records whose block is gone or owned by someone else. `DimensionManager.getWorld(dim) == null` skips the record rather than forcing a dimension load. | 7 new `EventHandlerTest` cases (unloaded chunk loaded, loaded chunk not reloaded, unloaded dimension skipped, missing block, changed owner, already-live not duplicated, top-half resolution, blacklisted dimension) |
| FEAT-3 config | `Sync.preLoad` gains `dimensionBlacklist`, `treadmillBlacklist` and `keepInventoryOnSync` (gameplay category, en_US names/comments). `Sync.isDimensionBlacklisted`/`isTreadmillEntityBlacklisted` cache the parsed comma lists keyed by the raw config string; `SyncAPI.powerFor` rejects a class (or subclass) on the treadmill list; `PacketSyncRequest` rejects requests to or from blacklisted dimensions; `TileEntityDualVertical.onResyncSnapshot` copies the carried inventory and hotbar slot into the snapshot when enabled. | `ConfigOptionsTest`, `PacketSyncRequestTest` blacklist cases, `TileEntityDualVerticalResyncTest` keep-inventory cases |
| Packet client handlers | New `PacketClientHandlerTest`: `PacketClearShellList`, `PacketPlayerEnterStorage` (storage and non-storage), `PacketNBT` (alive/not alive), `PacketPlayerDeath` (anim and absent player), `PacketShellState` remove. `Minecraft` is mocked statically; the test runtime now pins LWJGL 2.9.4 from `libraries.minecraft.net` so `Minecraft` can initialize headless. | 8 tests; `common.packet` 81.1 → 92.3 line / 70.0 → 81.6 branch |
| `Sync` lifecycle | `SyncLifecycleTest` covers `preLoad` on server and client (`ConfigHandler.createConfig`, properties, keybinds, both bus registrations, BackTools IMC), `load` (tick handlers, chunk callback, AE2/Waila IMC, treadmill defaults) and `serverStopped` detaching the registry data. | `common/Sync` 47 → 83 line |
| In-game registry persistence | The chunk save/unload/reload scenario now registers the constructor, asserts the persisted record exists while the chunk is unloaded, asserts re-registration on reload upserts without duplicating, and removes stored records in every scenario's cleanup. | `gameTestServer` 86 → 94/94 (`SYNC_GAMETEST_OK`) |

**Note:** the client-handler tests needed LWJGL on the test runtime classpath. `Minecraft.<clinit>` builds
`org.lwjgl.opengl.DisplayMode` constants; without the core LWJGL jar the class cannot initialize in a plain JVM.

Floors ratcheted: global 0.86 / 0.70; packet 0.90 line / 0.79 branch; `common.core` 0.88; block branch 0.57; the
mod entrypoint package 0.80 line / 0.77 branch (was 0.42 line only).

**Verification:** `./gradlew spotlessCheck check` (564 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 13 — session config sync, locale cleanup, golden NBT corpus, branch sweeps ✅

| Item | Change | Verification |
|---|---|---|
| ARCH-9 session sync | `PacketSession` keeps its frozen four-int prefix and appends `count` plus `(name, int)` for every INTEGER session property from `Sync.config.sessionProps` (capped at 256, legacy names skipped). `readFrom` tolerates a 16-byte old-server payload, ignores an out-of-range count, and on a non-client side drains the tail without calling `updateSession`. `TileEntityShellConstructor`/`TileEntityShellStorage`/`TileEntityTreadmill` now read `ratioRF`/`shellStoragePowerRequirement` through `getSessionInt`. | 4 new `PacketSessionTest` cases, `PacketCodecPropertyTest` length pin, TE stub updates + `receiveEnergyUsesTheSyncedRatioRfNotTheLocalValue` |
| ARCH-14 | iChunUtil moved from `api` to `implementation` (no public API type references it), so the CurseMaven coordinate no longer leaks onto consumers' compile classpath. | dependency scope only |
| FEAT-6 locales | 13 stub `.lang` files deleted (13 locales now fall back to `en_US`); `de_DE`, `es_ES`, `ko_KR`, `ru_RU` completed to exact parity with `en_US` (66 keys each). `LangFileTest` now asserts full key-set parity in addition to placeholder/duplicate/stray-`%` checks. | `LangFileTest.everyPackagedLocaleHasTheSameKeysAsEnglish` |
| Golden NBT corpus | Four checked-in compressed fixtures (`tile_entity_shell_storage/constructor/treadmill.dat`, `shell_registry.dat`) generated by the real `writeToNBT`; `GoldenNbtTest` loads them, asserts pinned fields and full re-serialized equality, and pins absent-key defaults plus unknown-key tolerance. | `GoldenNbtTest` |
| Block branch sweep | Closed `BlockDualVertical` branches in activation (FakePlayer, top-half pair, Morph, creative/remote, nametag matrix, treadmill leash/egg), collision/bounds, neighbor change, `removedByPlayer`, `breakBlock` (death packet, sync abort + drops, treadmill offsets) and `isSideSolid`. | `common.block` 84.6 → 97.1 line / 58.6 → 94.6 branch |
| Item / Waila / radial sweep | `ItemSyncBlockPlacer` snow/replaceable/placement faces, `ItemSyncCore`/`ItemBlockShell` branches, WAILA tooltip/body states and `RadialMenuSelection` filter/ordering branches. | `common.item` 100 / 97.6; `client.integration` 100 / 100; `client.core` 100 / 96.1 |

**Harness note:** real `Blocks.*` constants are null in the headless test JVM because `Blocks.<clinit>` reads an
empty block registry. Branch tests for conditions comparing against `Blocks.*` should use mocked `Block` values or
avoid relying on the vanilla registry being populated.

Floors ratcheted: global 0.89 / 0.79; block 0.95 / 0.90; packet 0.91 / 0.80; item 0.98 / 0.93;
client.integration 0.97 / 0.97; client.core 0.98 / 0.94.

**Verification:** `./gradlew spotlessCheck check` (670 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 14 — energy base, roster batching, shell lookups, core/shell branch sweeps ✅

| Item | Change | Verification |
|---|---|---|
| REF-11 energy base | New `EnergyHandlerBase extends TileEntity` (no `cofh.*` types, no `implements IEnergyHandler`) provides `extractEnergy`/`getEnergyStored`/`getMaxEnergyStored` (all 0) and `canConnectEnergy` via `isConnectionBlocked()`. `TileEntityDualVertical` and `TileEntityTreadmill` extend it and keep `@Optional.Interface` on the concrete class; constructor/storage/treadmill drop their duplicate overrides (each keeps its own `receiveEnergy`). | `EnergyHandlerBaseTest` (zero values, direction checks for `!top`/`!back`, representative `receiveEnergy`, reflection pins on the optional interface and `@Method` annotations) |
| PERF-8 batching | New appended `PacketShellList` (discriminator id 10) carries `count` + N copies of the `PacketShellState` payload without its `remove` boolean. `PacketShellState` factors `writeStateTo`/`readStateFrom`/`applyClient`; its own wire format is unchanged. `ShellHandler.updatePlayerOfShells(all=true)` sends one roster packet (none when empty); the single-shell path and `PacketClearShellList` are unchanged. | `PacketShellListTest`, updated `ShellHandlerTest`, `CommonProxyTest` (eleven packets, appended), `PacketCodecPropertyTest` relations |
| REF-10 helper slice | `BlockDualVertical` gains `getShellAt`, `getPair` and `resolveBottomShell`, replacing the duplicated y±1 lookups; `TileEntityTreadmill` gains `getLatchedEntity`/`setLatchedEntity` (field kept for compatibility). | Existing block suite (97.0 / 94.6) unchanged |
| Core branch sweep | `EventHandler` client handlers (`onKeyEvent`, `onRenderPlayer`, `onWorldLoad`), death/login/logout/drop branches, `isLiveShell`/`restoreStoredShell` mismatch paths, `CommandSync` describe/reset/list fallbacks, `ChunkLoadHandler` guards, `ServerTaskQueue` edge cases. | `common.core` 90.0 → 99.4 line / 72.6 → 98.8 branch |
| Shell/api/Sync sweep | `ShellRegistryData.Record` null/equality/matches branches, `ShellState.compareTo`, `SyncStartEvent.getTargetDimension` null-world cases, `Sync` IMC/hardmode/session-helper branches. | `common.shell` 99.6 / 94.9; `api` 100 / 100; `common/Sync` 90.1 / 87.1 |

Floors ratcheted: global 0.92 / 0.85; core 0.98 / 0.96; shell 0.98 / 0.93; api 0.97 / 0.97; common 0.88 / 0.85;
packet 0.93 / 0.82.

**Verification:** `./gradlew spotlessCheck check` (741 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 15 — block→TE logic move, packet pos helpers, tileentity and leftover coverage sweeps ✅

| Item | Change | Verification |
|---|---|---|
| REF-10 full move | `onBlockActivated`, `breakBlock` and `removedByPlayer` now delegate to `TileEntityDualVertical.onActivated`/`onBroken`/`onRemovedByPlayer` with per-type overrides in `TileEntityShellConstructor`, `TileEntityShellStorage` and `TileEntityTreadmill` (`broadcastShellDeath`/`onBrokenServer` split); `BlockDualVertical` dropped from 721 to 396 lines and keeps only lookup/dispatch/placement. Added the missing `World` import in the treadmill. | Existing 118 block tests, new treadmill/block cases, `gameTestServer` 94/94 |
| REF-13 pos helpers | New `PacketBuf.writePos(ByteBuf, x, y, z)` and `PacketBuf.readPos(ByteBuf)` returning an immutable `Pos`; used in `PacketShellDeath`, `PacketPlayerEnterStorage`, `PacketZoomCamera`, `PacketSyncRequest`, `PacketShellState.writeStateTo/readStateFrom` and `PacketShellList`. | `PacketBufTest` byte-level order/edge cases; all existing codec byte-length pins unchanged |
| Tileentity sweep | Treadmill `updateEntity`/`scanForEntities`/`tryLatch`/resync/particles/NBT branches, storage occupancy/power/preview `createPlayer`, constructor watcher/door branches, dual-vertical resync timeline/skin/treadmill-ring/health branches, preview-equip cache and `canSavePlayer` wrap. | `common.tileentity` 83.1 → 99.8 line / 67.9 → 99.5 branch; `TileEntityTreadmill` 76.4 → near-full |
| Packet / Morph / leftover sweep | `PacketShellDeath` client branch (with a `WorldProvider` set on the mocked `WorldClient`), `PacketShellState` apply/tag branches, `PacketSession` remaining branches, `MorphCompat` delegation tests, `Sync` sender branch, item/radial/block leftover branches. | `common.packet` 94.8 → 99.2 / 84.1 → 92.9; `common.core` 100 / 98.8; block 100 / 98.7 |

Floors ratcheted: global 0.98 / 0.96; tileentity 0.98 / 0.98; packet 0.97 / 0.90; core 0.98 / 0.97; block 0.98 / 0.96.

**Verification:** `./gradlew spotlessCheck check` (837 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 16 — radial UX, destination warnings, particle throttle, README, leftover branches ✅

| Item | Change | Verification |
|---|---|---|
| FEAT-7 | `RadialMenuSelection.displayName` draws `[Home] ` before home shells and falls back to `x, y, z` for blank names; `TickHandlerClient` uses it for the radial list. `PacketPlayerEnterStorage` sends `chat.sync.radial.empty` and leaves the radial closed when the client shell list is empty. Keys added to all five locales. | `RadialMenuSelectionTest`, `PacketClientHandlerTest` (empty and seeded radial), lang parity |
| FEAT-9 (warning slice) | `PacketSyncRequest` sends `chat.sync.targetUnavailable` when the destination world or tile entity is missing, and `chat.sync.targetChunkUnloaded` (once, sync still proceeds) when the destination chunk is not loaded. | `PacketSyncRequestTest` (3 new cases), lang parity |
| PERF-18 | Client particle rolls on `TileEntityTreadmill` run only on even total world ticks (`PARTICLE_ROLL_INTERVAL = 2`), halving particle spawns at unchanged per-roll probability. | `TileEntityTreadmillTest` cadence test |
| REF-22 | Renaming `TileEntityDualVertical` would change the public `SyncStartEvent#getShell()` type, so the asymmetry with `TileEntityTreadmill` is documented on the class javadoc instead. | comment |
| README | Added "Requirements" (MC 1.7.10/Forge, required iChunUtil, optional Morph/CoFH/WAILA) and "Configuration" (all 15 options, defaults, categories) sections. | README |
| Leftover branch sweep | `Sync.serverStarted`, shell null-guard branches, `PacketBuf.Pos.toString`, null-roster `PacketShellList`, origin-null-world zoom finish, item vine/tallgrass/deadbush face test, block/core unreachable-branch documentation. | 858 tests total |

Skipped (documented in the sweep): `Sync.mapHardmodeRecipe` (Mockito cannot instrument `CraftingManager` headless — its
static initializer NPEs), `PacketSession`'s unreachable pre-check, `ShellHandler` null-tile guards, and three
contradictory/unreachable guards.

Floors ratcheted: global 0.98 / 0.97; packet 0.98 / 0.93; shell 0.98 / 0.97; block 0.98 / 0.97; core 0.98 / 0.98;
item 0.98 / 0.97; common/Sync 0.90 / 0.86.

**Verification:** `./gradlew spotlessCheck check` (858 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 17 — client model/cache refactors, PIT mutation testing, Sync recipe seam ✅

| Item | Change | Verification |
|---|---|---|
| PERF-13/15 | `ModelPixel` precomputes per-pixel jitter/shatter factors lazily (rebuilt if `rand` is replaced), so warm frames issue 0 `Random` calls; `ModelShellConstructor` uses fixed scratch index arrays and in-place selection instead of per-frame `ArrayList` copies/removes. Model structure goldens unchanged. | `ModelRenderBudgetTest`, `ShellConstructorRenderAllocationTest`, `ModelStructureGoldenTest` |
| PERF-7 | `TickHandlerClient.getRadialShells` caches the sorted/filtered list with automatic invalidation (dirty flag, list/element identity+size, filter inputs, locked storage). | `TickHandlerClientRadialCacheTest` |
| PERF-16/17 (+ PERF-14 durable slice) | `EntityShellDestruction` no longer owns a `ModelPixel`; the renderer uses one static `SHARED_MODEL`. Skin caches are access-order LRU maps capped at 16, evicted/cleared texture ids are deleted through an overridable seam, and `clearSkinCaches` runs on disconnect/unload. | `RenderShellDestructionTest` |
| PIT mutation testing | `pitestCli` (PIT 1.7.4 command-line on the Java 8 toolchain) plus `pitest -PpitestClass=…` / `pitestAll` tasks in `addon.gradle.kts`; not wired into `check`. On `ShellRegistryData` (73), `PacketBuf` (2), `ShellState` (15) and `CommandSync` (52): 142 mutants, 136 killed, 6 documented equivalent survivors. Ten non-equivalent survivors killed with new tests. | `docs/MUTATION-TESTING.md`, `./gradlew pitestAll` |
| Sync recipe seam | `mapHardmodeRecipe` now delegates to `removeSyncCoreRecipes(List)` and `addHardModeRecipe()`; both covered with crafted `ShapedRecipes`/`GameRegistry` static mocks. | `common/Sync` 91.9 → 97.0 line / 100 branch |

Floors ratcheted: global 0.99 / 0.98; common/Sync 0.95 / 0.97.

**Verification:** `./gradlew spotlessCheck check` (884 tests), `./gradlew gameTestServer` (94/94, `SYNC_GAMETEST_OK`)
and `./gradlew pitestAll` (136/142 mutants killed).

#### Batch 18 — confirmation flow, radial render hoists, cross-dimension bit-equality ✅

| Item | Change | Verification |
|---|---|---|
| FEAT-9 confirmation flow | Server-bound `PacketSyncRequest` appends a `boolean confirmed` (legacy 32-byte frames decode as false). Unconfirmed requests for an unloaded target chunk send a new client-bound `PacketSyncConfirm` (appended discriminator id 11) and return without mutating state; the client stores a 5 s single-use pending target (`SyncConfirmation`) and shows `chat.sync.confirmChunkUnloaded`. `EventHandler.onKeyEvent` passes `confirmed` via `SyncConfirmation.consume(...)`; confirmed requests warn (`chat.sync.targetChunkUnloaded`) and sync as before. Lang key added to all five locales. | `PacketSyncRequestTest` (three-way chunk cases + non-MP guards), `PacketSyncConfirmTest`, `SyncConfirmationTest`, `EventHandlerTest`, `CommonProxyTest` (12 packets), `PacketCodecPropertyTest` (33-byte + legacy decode) |
| PERF-11/12 safe slice | `hideGUI` save/restore hoisted out of `drawEntityOnScreen` to once per radial frame; color-material and alpha-test GL state hoisted around the shell loop; home icons collected during the loop and drawn in one Tessellated pass with a single `txHome` bind and one draw call at the exact previous positions/scales/Z. | `TickHandlerClientRadialRenderTest` (pure layout + static-GL11 bind/draw/state counters + source hoist guards) |
| Cross-dimension bit-equality | New `CrossDimensionInventoryBitEqualityTest`: runs a dim 0 → Nether sync request through `ServerTaskQueue` with real shell TEs and a rich player snapshot (inventory/ender items/ForgeData/XP/health + custom item NBT), asserts the stored carried payload is byte-identical after the one documented `sync_playerGameMode` key addition, round-trips through `PacketNBT`, and checks the constructor target path. | 3 tests in `packet/CrossDimensionInventoryBitEqualityTest` |
| Final branch sweep | Closed remaining reachable branches (`TileEntityTreadmill` out-of-range face default, constructor top-half watcher tick, base `onActivated`/`broadcastShellDeath`, `ShellHandler` null tile record, non-MP `PacketSyncRequest` guards, `PacketSyncConfirm` execute/server + null-player branches). Remaining misses are documented unreachable guards plus `Sync`'s `CraftingManager.getInstance()` line. | `common.packet` 100 % line / 96.4 % branch; 916 tests total |

Floors ratcheted: packet 0.98 / 0.95 (global stays 0.99 / 0.98).

**Verification:** `./gradlew spotlessCheck check` (916 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 19 — `Sync` relocation, identity constants, release version handshake ✅

| Item | Change | Verification |
|---|---|---|
| Package relocation | `Sync` moved from `com.mrfuzzihead.sync.common` to `com.mrfuzzihead.sync`; all imports updated; `SyncLifecycleTest` moved to the matching `com.mrfuzzihead.sync` test package so the package-private lifecycle seams stay encapsulated. | compile + `SyncLifecycleTest` |
| Identity constants | New `com.mrfuzzihead.sync.common.Constants` (`MOD_ID = "sync"`, `MOD_NAME = "Sync"`) backs `@Mod`, `@Instance`, the config handler, the logger and the update checker. | `ConstantsTest`, `SyncMetadataTest` (annotation, instance and name checks) |
| Release version handshake | Removed `acceptableRemoteVersions = "*"`: FML's default handshake requires an exact mod-version match, so mismatched clients/servers are rejected at join time once releases are tagged. | `SyncMetadataTest.acceptableRemoteVersionsUsesForgeDefault` |
| Deferred items confirmed | PERF-11/12/14 remain listed as deferred in this document (PERF-11/12 safe slices and PERF-18 landed earlier); no work was taken on them in this batch. | audit rows + deferred table |

Floors: the entrypoint rule covers both `com.mrfuzzihead.sync` and `com.mrfuzzihead.sync.common` at 0.95 line /
0.97 branch (measured 97.0 / 100 and 100 / 100 respectively); global 0.99 / 0.98 unchanged.

**Verification:** `./gradlew spotlessCheck check` (919 tests) and `./gradlew gameTestServer` (94/94,
`SYNC_GAMETEST_OK`).

#### Batch 20 — README overhaul, `Constants` relocation, LGPL-3.0 packaging audit ✅

| Item | Change | Verification |
|---|---|---|
| Constants relocation | `SyncConstants` renamed to `com.mrfuzzihead.sync.common.Constants`; tests moved to `ConstantsTest` and `SyncMetadataTest`/`MetadataTest` updated. | compile + annotation/metadata tests |
| README | Rewritten with status badges (Minecraft 1.7.10, Forge 10.13.4.1614, iChunUtil 4.2.3, Java 8, LGPL-3.0), features, requirements, installation, usage, recipes, full configuration tables, commands, modder API/IMC, languages, build/test commands, license and credits. | README |
| License compliance | Replaced the leftover MIT template placeholder at `src/main/resources/LICENSE` (which was being packaged in the jar) with real license packaging: every `Jar` task now ships `COPYING` (GPLv3) and `COPYING.LESSER` (LGPLv3) under `META-INF/`. Verified root license files are the canonical GPLv3/LGPLv3 texts added by iChun in 2013; README now documents LGPL-3.0 terms and source availability. | `jar` contents, `COPYING*` diff vs upstream history |

**Verification:** `./gradlew spotlessCheck check` and `./gradlew gameTestServer`; built jar contains
`META-INF/COPYING` and `META-INF/COPYING.LESSER` and no placeholder `LICENSE`.

#### Batch 21 — client runtime fixes (load-order crash, legacy skin download) ✅

Found by running a real dev client (`runClient`), which neither the headless unit suite nor the dedicated-server
`gameTestServer` replicates.

| Item | Change | Verification |
|---|---|---|
| Client boot crash | `mcmod.info` had `useDependencyInformation: true` with only `requiredMods: ["iChunUtil"]`, which made FML ignore `@Mod(dependencies=...)`; iChunUtil's pre-initialization then ran after Sync's, so `Sync.preLoad` called `iChunUtil.proxy.registerKeyBind` before `ClientProxy.tickHandlerClient` existed (NPE at `ClientProxy.registerKeyBind:103`). Set `useDependencyInformation: false` so FML parses the annotation (`required-after:iChunUtil@[4.0.0,)`), and moved client keybind registration into `Sync.load` (after every mod's pre-initialization) as defense in depth. | `MetadataTest` (`mcmodInfoLeavesDependencyOrderingToTheModAnnotation`), `SyncMetadataTest` version-range pin, `SyncLifecycleTest` load-phase keybind test; verified with `./gradlew runClient` (preInit order iChunUtil → sync, no crash) |
| Legacy skin download | `TileEntityDualVertical.updateEntity` called `AbstractClientPlayer.getDownloadImageSkin(...)`, whose 1.7.10 implementation hardcodes the dead `http://skins.minecraft.net/MinecraftSkins/...` URL; every shell resync spawns a background `ThreadDownloadImageData` thread that logs `UnknownHostException`. Replaced with `clientSkinForOwner()`: reuse the local player's SkinManager-loaded skin when the shell belongs to them, otherwise fall back to Steve, with no legacy download. | `TileEntityDualVerticalTest` (local-owner skin, other-owner fallback, static check that `getDownloadImageSkin` is never called) |

**Test gap:** unit tests mocked iChunUtil's proxy/`TextureManager` and the gameTest harness boots a dedicated server
(`world.isRemote == false`), so neither FML's real client mod-ordering nor vanilla's background texture downloader ran
in CI. Real `runClient` smoke checks remain a manual step.

**Verification:** `./gradlew spotlessCheck check` (922 tests), `./gradlew gameTestServer` (94/94), and a manual
`./gradlew runClient` boot through initialization/resource reload with no crash report or skin-download error.

#### Batch 22 — shell-frame Z-fighting and optional-mod integration coverage ✅

| Item | Change | Verification |
|---|---|---|
| Z-fighting | `TileRendererDualVertical` disabled backface culling around the pass-0 shell model render (`glDisable(2884)`/`glEnable(2884)`). The frame is built from touching closed cuboids whose seam faces are coplanar and opposite-facing; with culling off both faces rasterized at the same depth, making corners shimmer. Culling now stays enabled (the alpha pass already ran with culling on). | `TileRendererDualVerticalCullingTest` renders constructor and storage pass 0 with a static GL11 mock and asserts culling is never disabled/enabled; manual client check pending |
| Optional-mod coverage | With the optional mods now on the dev/test runtime via `devOnlyNonPublishable(rfg.deobf(...))`: new `CoFHIntegrationTest` pushes RF from a treadmill into a real CoFH `TileEnergyHandler`/`EnergyStorage` (and a full handler refuses more); `WailaShellProviderTest` registers through the real `ModuleRegistrar` (headless lang/config lookups mocked); `MorphCompatTest` pins the real `morph.api.Api` method signatures; `SyncLifecycleTest` covers `load` detecting Morph/CoFH present; `ServerGameTests` asserts the optional-mod flags match `Loader.isModLoaded` and iChunUtil loads. | 928 unit tests; `gameTestServer` 97/97 |

**Verification:** `./gradlew spotlessCheck check` (928 tests) and `./gradlew gameTestServer` (97/97,
`SYNC_GAMETEST_OK`).

#### Deferred beyond batch 6 (explicitly out of scope for this goal)

| Item | Why it was not done |
|---|---|
| PERF-11, PERF-12 remainders, PERF-14 render-thread slice — client render hot paths | Per-shell player-entity render (avatar texture cache), per-shell HUD text draws and async skin restitching need a visual oracle; the safe hoists/batching landed in batch 18 |


---

## 1. Correctness bugs

Severity: **Critical** = data loss / exploit / crash; **High** = wrong behavior in normal play; **Medium** = wrong in an edge case or a config-dependent path; **Low** = cosmetic/robustness.

| ID | Severity | Finding | Location |
|---|---|---|---|
| BUG-1 | High | ✅ **Fixed (batch 1)** — owner and inventory are persisted unconditionally | `common/tileentity/TileEntityDualVertical.java:343-353` |
| BUG-2 | High | ✅ **Fixed (batch 1)** — single-pass filter in `RadialMenuSelection` | `client/core/TickHandlerClient.java:324-341`, `common/core/EventHandler.java:84-101` |
| BUG-3 | High | ✅ **Fixed (batch 3)** — server-bound packets are queued and drained at `ServerTickEvent` START | `ServerTaskQueue` + the two server-bound packets |
| BUG-4 | Medium | ✅ **Fixed (batch 2)** — death is canceled when a shell is queued, and player drops are suppressed while syncing | `common/core/EventHandler.java:282-320` |
| BUG-5 | Medium | ✅ **Fixed (batch 2)** — `withKeepInventoryDisabled` restores the rule in `finally` | `TileEntityDualVertical.java:190-220` |
| BUG-6 | Medium | ✅ **Fixed (batch 2)** — `withDamageType` restores the static damage type in `finally` | `BlockDualVertical.java:125-130`, `:581-584` |
| BUG-7 | Medium | ✅ **Fixed (batch 2)** — `tryLatch` checks `instanceof` + registration; `powerOutput` is null-safe | `TileEntityTreadmill.java:371-372`, `:62-70`, `:111-127` |
| BUG-8 | Medium | ✅ **Fixed (batch 2)** — null tickets are not cached and a quota miss is retried later | `common/core/ChunkLoadHandler.java:78-115` |
| BUG-9 | Medium | ✅ **Fixed (batch 1)** — write side now matches the read side for constructors | `TileEntityDualVertical.java:382-384` vs `PacketShellState.java:58-60` |
| BUG-10 | Medium | ✅ **Fixed (batch 1)** — `@Instance("sync")` matches the modid | `common/Sync.java:68` |
| BUG-11 | Low | ✅ **Fixed (batch 2)** — step is clamped and the signal is capped at 15 | `BlockDualVertical.java:637-648` |
| BUG-12 | Low | ✅ **Fixed (batch 2, completed batch 7)** — `rfPerTick` returns 0 for a non-positive ratio; the `ratioRF` config minimum is now 1 | `TileEntityTreadmill.java:276`, `Sync.java:178-184` |
| BUG-13 | Low | ✅ **Fixed (batch 7)** — the floor-removal path drops one placer and clears the orphaned top half | `BlockDualVertical.java:413-421` |
| BUG-14 | Low | ✅ **Fixed (batch 7)** — a same-class partner with a stale link is cleared by `removedByPlayer`/`breakBlock` | `BlockDualVertical.java:413-435` |
| BUG-15 | Low | ✅ **Fixed (batch 19)** — `acceptableRemoteVersions` removed entirely; FML's default handshake now requires matching mod versions at join time (the batch-8 `"*"` relaxation was reversed for tagged releases) | `Sync.java` (`@Mod`), `SyncMetadataTest.acceptableRemoteVersionsUsesForgeDefault` |

### BUG-1 — a world save during a sync destroys the backup body ✅ **FIXED (batch 1)**

`PacketSyncRequest` sets `originShell.canSavePlayer = -1`. On the next tick `updateEntity` turns that into `60` and counts down (`TileEntityDualVertical.java:289-295`), so for exactly 60 ticks (3 s at 20 TPS) `canSavePlayer > 0`. While that is true:

```java
// TileEntityDualVertical.java:349-351
tag.setString("playerName", this.canSavePlayer > 0 ? "" : this.playerName);
tag.setTag("playerNBT", this.canSavePlayer > 0 ? new NBTTagCompound() : this.playerNBT);
```

`writeToNBT` is the **disk** serializer as well as the description-packet serializer. Autosave runs every 900 ticks, `/save` is manual, and a crash-restore is possible. Any save landing in that window persists an ownerless, inventory-less shell — the player's backup life is silently gone.

The same suppression is shipped to clients via `getDescriptionPacket` (`:337-341`), so nearby clients also see the shell empty for those 3 s.

**Fix:** stop overloading one int for "suppress network sync" and "suppress persistence". Persist the real NBT always; mark the transient suppression in a field that `writeToNBT` does not persist, and give the description packet its own slim serializer (see PERF-6).

### BUG-2 — double removal in the radial filter ✅ **FIXED (batch 1)**

```java
// TickHandlerClient.java:324-341 (identical logic in EventHandler.java:84-101)
for (int i = selectedShells.size() - 1; i >= 0; i--) {
    ShellState state = selectedShells.get(i);
    if (state.playerState == null || state.dimension != mc.theWorld.provider.dimensionId && (...)) {
        selectedShells.remove(i);          // shift: index i now holds the element that was at i+1
    }
    if (this.lockedStorage != null && this.lockedStorage.xCoord == state.xCoord && ...) {
        selectedShells.remove(i);          // removes a DIFFERENT element
    }
}
```

Two independent consequences:

- When both conditions match the same element, the second `remove(i)` deletes the element that was previously at `i+1` (already filtered), i.e. a shell silently disappears from the radial menu.
- When the matching element is at the last index (`i == size-1`), the second `remove(i)` is out of bounds → `IndexOutOfBoundsException` **inside `RenderTickEvent`**, which is logged and re-thrown every frame while the menu is open.

The second condition is the origin storage, which is always one of the player's own shells and is present in the list sent on entry — so the collision is the normal case, not a corner case.

**Fix:** one pass, at most one removal per index (`i--` already handles the shift), or build the filtered list once per packet instead of once per frame (PERF-7).

### BUG-3 — packet handlers execute off the server thread ✅ **FIXED (batch 3)**

Verified in the resolved `iChunUtil-229060-2338149.jar`:

- `ChannelHandler.getChannelHandlers` calls `NetworkRegistry.newChannel(name, handler)`, which produces an `EnumMap<Side, FMLEmbeddedChannel>` with **both** sides using the same codec, then installs `PacketExecuter` into each pipeline.
- `PacketExecuter.channelRead0` resolves the `EntityPlayer` and calls `packet.execute(side, player)` **directly** — there is no `MinecraftServer.func_152344_a` / `IThreadListener` hop and no direction whitelist.

Consequences traced through this mod's handlers:

- `PacketSyncRequest.execute` writes TE NBT, calls `markBlockForUpdate`, `EntityPlayerMP.writeToNBT` and `MinecraftForge.EVENT_BUS.post` off-thread.
- `PacketNBT.readFrom` / `PacketShellState.readFrom` mutate fields from the I/O thread.
- Any registered packet is accepted from either direction, which is what makes SEC-1/SEC-2 reachable.

**Fix:** one dispatcher used by every `execute`/`readFrom` that has side effects: `if (side.isServer()) MinecraftServer.getServer().func_152344_a(runnable) with a size/field validation gate`, and reject client-bound packets that arrive on the server.

### BUG-4 — death is never canceled, so drops and death both happen ⚠️ **FIXED (batch 2)**

`onLivingDeath` (`EventHandler.java:282-320`) finds a shell, restores health to 20, sets `isDeathSyncing`, and queues the resync — but never calls `event.setCanceled(true)`. `LivingDeathEvent` *is* `@Cancelable` in 1.7.10 and Forge's `ForgeHooks.onLivingDeath` returns early when it is canceled. Nothing in this mod handles `PlayerDropsEvent` (the only occurrence is the deliberate `FakePlayer` drop simulation in `BlockDualVertical`).

So the dying body still drops its inventory into the world, and then the resync restores the *shell's* stored snapshot into the new body. The player therefore ends up with both the shell's gear and the dropped gear available to anyone nearby, plus the death is recorded in stats/scoreboard — which is also the wrong foundation for the hardcore "extra life" promise.

**Fix:** cancel the event when a shell is found, and add a regression test that `PlayerDropsEvent` is not posted for a player in `syncInProgress`. Confirm the hardcore ban path afterwards.

### BUG-5 / BUG-6 — global state mutated without `try`/`finally` ✅ **FIXED (batch 2)**

```java
// TileEntityDualVertical.java:193-220
boolean keepInv = world.getGameRules().getGameRuleBooleanValue("keepInventory");
world.getGameRules().setOrCreateGameRule("keepInventory", "false");
EntityPlayerMP dummy = new EntityPlayerMP(...);
dummy.clonePlayer(player, false);
...
world.getGameRules().setOrCreateGameRule("keepInventory", keepInv ? "true" : "false");
```

If the `EntityPlayerMP` constructor or `clonePlayer` throws (mods do this), the **server-wide** `keepInventory` gamerule stays `false` for everyone, permanently. The same shape appears in `BlockDualVertical` with `DamageSource.outOfWorld.damageType` (a mutable singleton), which leaves every subsequent death message reading `"shellConstruct"` / `"syncFail"`.

**Fix:** `try`/`finally`, four lines each. The tests in §7.2 make both a red build.

### BUG-7 — unguarded treadmill lookups ✅ **FIXED (batch 2)**

```java
// TileEntityTreadmill.java:371-372
power = Sync.treadmillEntityHashMap.get(this.latchedEnt.getClass()).intValue();
```

`isEntityValidForTreadmill` protects the *server* latch, but the client latch paths (`updateEntity` at `:62-70` and `:111-127`) take an entity id out of NBT, look it up, and cast to `EntityLiving` with no `instanceof`. Entity ids are recycled across restarts, so a dropped item, arrow or mod entity can become `latchedEnt`. Then:

- the cast throws `ClassCastException` on the client (NPE if the entity is not living), or
- `powerOutput()` throws `NullPointerException` for any class missing from the map — reachable from WAILA's tooltip and from `TileEntityDualVertical.powerAmount()` in the same frame.

**Fix:** resolve with `Entity e = getEntityByID(id); if (e instanceof EntityLiving && isEntityValidForTreadmill(e)) {...} else { latchedEntId = -1; latchedEnt = null; }`, and `Integer p = map.get(cls); if (p == null) return 0;`.

### BUG-8 — a lost chunk ticket permanently disables that shell's chunk loading ✅ **FIXED (batch 2)**

```java
// ChunkLoadHandler.java:72-108
Ticket ticket = null;
if (!isAlreadyChunkLoaded(...)) { ticket = ForgeChunkManager.requestTicket(Sync.instance, world, Type.NORMAL); ... }
shellTickets.put(dv, ticket);                       // may store null
...
// :114
return shellTickets.containsKey(dualVertical) || ...;
```

Forge returns `null` when the per-mod ticket quota (default 200) is exhausted, or when tickets are already being released. After that, `containsKey` is `true` forever, so the shell is never retried and never chunk-loaded — which, combined with the memory-only registry (ARCH-6), is exactly how a player loses an "extra life" without any error.

**Fix:** never store a null ticket, and require a non-null value in `isAlreadyChunkLoaded`. Also see PERF-3: the ticket is requested *before* the `allowChunkLoading` check.

### BUG-9 — the constructor payload has a stray tag on the wire ✅ **FIXED (batch 1)**

`writeShellStateData` (`TileEntityDualVertical.java:368-386`) unconditionally calls `ByteBufUtils.writeTag(...)`, while `PacketShellState.readFrom` only reads it when `!isConstructor`. `PacketShellStateTest:103-104` already documents this with `assertTrue(buffer.readableBytes() > 0)` and a comment.

It does not corrupt the stream today because iChunUtil frames each packet with a length prefix, but it wastes ~200 bytes per constructor shell per roster refresh and it is a trap for the next person who adds a field. **Fix:** guard the write with the same condition. This is a wire change for constructor packets only, so ship it deliberately and rewrite the pinned test (see TEST-2).

### BUG-10..15 (lower severity) ✅

- **BUG-10** `@Instance("Sync")` vs `modid = "sync"` — worked around by FML, but it is the same casing defect that makes ARCH-2 silent, and any future `@Instance`-based lookup will disagree with `Loader.isModLoaded("sync")`.
- **BUG-11** `getComparatorInputOverride` computes `requirement / 15` as integer division, then `float / 0`. No crash (`+Infinity` → `(int)` saturates), but with a legal config below 15 the comparator reports a signal far above 15. Clamp with `Math.max(1, requirement / 15)` and cap the result at 15.
- **BUG-12** `powerOutput() / ratioRF` with `ratioRF == 0` (the property minimum is 0) gives `Infinity`, then `(int)` saturates to `Integer.MAX_VALUE` into every adjacent `IEnergyHandler`. Change the minimum to 1 and clamp at the use site.
- **BUG-13** `onNeighborBlockChange` deletes the bottom half when the block *below* is not an opaque cube (`isOpaqueCube()`), which includes glass, slabs and farmland. The deletion path drops nothing because only `removedByPlayer` drops.
- **BUG-14** Both `removedByPlayer` and `breakBlock` assume the partner TE is present. A half orphaned by a chunk edit, `/setblock`, or a worldgen mod is never cleaned up.
- **BUG-15** `acceptableRemoteVersions` is compared with `DefaultArtifactVersion(Tags.VERSION)`. In a tagged build (`4.0.1`) matching-version clients pass. In a dev build the version is a git hash; matching dev builds share it, so the default exact-match handshake works for both dev and tagged builds. (Batch 8 temporarily set `"*"`; batch 19 removed the attribute again for releases.)

---

## 2. Security and client-trusted data

Threat model: a player running a modified client can send **any** registered packet on the `Sync` channel, with **any** field values (BUG-3). Nothing below requires access to the server console.

### SEC-1 — `PacketUpdatePlayerOnZoomFinish` is an unvalidated teleport ✅ **Critical — FIXED (batch 1)**

```java
// PacketUpdatePlayerOnZoomFinish.java:48-55
player.setLocationAndAngles(this.posX, this.posY, this.posZ, this.rotationYaw, this.rotationPitch);
FMLCommonHandler.instance().getMinecraftServerInstance().getConfigurationManager()
    .syncPlayerInventory((EntityPlayerMP) player);
```

Eight raw values straight off the wire. No check that a zoom/animation ever started, that the destination corresponds to a shell tile entity, or that the player is anywhere near anything. One packet moves the player anywhere in their current dimension — through walls, into unloaded chunks, into protected regions, bypassing every region/claim protection that trusts position.

**Fix:** the packet should carry no coordinates. The server already knows the destination (`targetShell` in `PacketSyncRequest`); this packet should only mean "client animation finished" and the resync should read the tile entity's own position and `face`. A range clamp is a second layer, not the fix.

### SEC-2 — `PacketSession` lets any client rewrite server gameplay config ✅ **Critical — FIXED (batch 1)**

```java
// PacketSession.java:20-29
public void readFrom(ByteBuf buffer, Side side) {
    Sync.config.updateSession("shellConstructionPowerRequirement", buffer.readInt());
    Sync.config.updateSession("allowCrossDimensional", buffer.readInt());
    Sync.config.updateSession("overrideDeathIfThereAreAvailableShells", buffer.readInt());
    Sync.config.updateSession("hardMode", buffer.readInt());
}
public void execute(Side side, EntityPlayer player) { Sync.mapHardmodeRecipe(); }
```

The channel is registered on both sides with one codec and no direction filter (verified in iChunUtil bytecode). The server broadcasts this packet on login, but nothing distinguishes an inbound one, and `readFrom` — which runs on the *receiving* side — is the mutator. A client can therefore set `shellConstructionPowerRequirement = 0` (which removes the progress gate in `PacketSyncRequest.java:86`), flip `allowCrossDimensional`, or flip `hardMode` and have the server rebuild the Sync Core recipe with a beacon.

**Fix:** make the config sync a distinct server→client packet whose `readFrom` performs no side effects, reject it when `side == Side.SERVER`, and validate every range before `updateSession`.

### SEC-3 — the entire cross-dimension policy is client-side ✅ **High — FIXED (batch 2)**

`PacketSyncRequest.execute` validates only:

1. both worlds are loaded,
2. both tile entities are `TileEntityDualVertical`,
3. both `getPlayerName()` values match the sender,
4. the target is finished (`constructionProgress >= requirement`) or the storage is `syncing`.

It does **not** check `allowCrossDimensional`, the End restriction, `player.dimension == dimID`, or any distance. Those live in `EventHandler.onKeyEvent:86-92` (the radial menu) and in the death path. A modified client sends one `PacketSyncRequest` with `dimID = 0, shellDimID = 1` and travels into the End regardless of configuration — the exact case the config comment warns about.

It also means a player can trigger a sync from any of their own storage blocks while standing anywhere on the map: a free long-range teleport that additionally writes their inventory NBT into a block they are nowhere near.

**Fix:** replicate the policy on the server before accepting: `player.dimension == dimID`, `getDistanceSq(x+0.5, y, z+0.5) < 4`, `allowCrossDimensional` (including the End special case), and a new dimension blacklist (FEAT-3). Resolve `top` to the bottom half before mutating — a request addressed to the upper half skips the whole resync block (`if (!this.top …)`) and leaves the player in permanent limbo.

### SEC-4 — client-only payloads accepted on the server ✅ High (crash class)

`PacketZoomCamera.readFrom` writes into `Sync.proxy.tickHandlerClient.*`; that field is declared on `CommonProxy` but only assigned in `ClientProxy`, so a dedicated server receiving this packet dereferences `null`. `PacketNBT.execute` calls a `@SideOnly(CLIENT)` method that FML's `SideTransformer` strips from server classes → `NoSuchMethodError`. Both are reachable by a client that sends a server-bound packet of the wrong type.

Also: `PacketNBT.readFrom` accepts an arbitrary-depth `NBTTagCompound`; 1.7.10's `CompressedStreamTools.read` has no depth limit, so a crafted tag can `StackOverflowError` the handler thread. ⚠️ exact failure mode (disconnect vs crash report) needs a live test.

**Fix:** `if (side != Side.CLIENT) return;` at the top of every client-only `readFrom`/`execute`, plus one size/depth cap for inbound NBT tags.

### SEC-5 — `CommandSync` is incidental rather than deliberate ✅ Low

`getRequiredPermissionLevel()` is not overridden, so it relies on `CommandBase`'s implicit 4. `args.length == 1` (`/sync clear`) falls through to the *clear* usage string, and `getCommandUsage` returns the raw translation key (`"chat.command.sync.usage"`), which vanilla prints verbatim. `getPlayer()` resolves online players only, so a player stuck out of the game cannot be cleared at all.

**Fix:** override the permission level, route on `args.length` before `args[0]`, translate the usage string, and accept offline names once ARCH-6 lands.

---

## 3. Performance

Measured baseline: none (no profiler run). Every item states its cost model so it can be prioritized without a flame graph. Items marked ⚠️ should be confirmed on a busy test server before optimizing.

### Server-side hot paths

| ID | Finding | Location | Cost model |
|---|---|---|---|
| PERF-1 | Client shell list grows without bound — duplicates every entry on every packet | `PacketShellState.java:86-104` | ✅ **Fixed (batch 1)** |
| PERF-2 | `isShellAlreadyRegistered` is `containsValue` on a `HashMultimap` | `ShellHandler.java:54-56` | ✅ **Fixed (batch 2)** — identity set, O(1) |
| PERF-3 | Chunk ticket requested *before* the `allowChunkLoading` check, then defeated by reflection | `ChunkLoadHandler.java:72-108` | ✅ **Fixed (batch 2)** — early return, reflection deleted |
| PERF-4 | Treadmill runs an entity AABB query every tick, unconditionally | `TileEntityTreadmill.java:149-159` | ✅ **Fixed (batch 5)** — idle scans every 4th tick |
| PERF-5 | `powerAmount()` does 8 TE lookups and is called 3–5× per tick per unit | `TileEntityDualVertical.java:307-321` | ✅ **Fixed (batch 5)** — neighbour lookup cached per world tick |
| PERF-6 | Description packets ship the entire player NBT (inventory, armor, ender chest, ForgeData) | `TileEntityDualVertical.java:337-341, 351` | ✅ **Fixed (batch 6, M1)** — slim tag; `playerNBT` only while syncing |
| PERF-7 | Radial menu copies and sorts the whole shell list every frame | `TickHandlerClient.java:321-322` | ✅ **Fixed (batch 17)** — `TickHandlerClient.getRadialShells` caches the sorted/filtered list and invalidates on dirty flag, list/element changes, filter inputs or locked-storage identity |
| PERF-8 | `updatePlayerOfShells` fans out one packet per shell and re-parses the whole inventory for each | `ShellHandler.java:58-89`, `TileEntityDualVertical.java:383` | ✅ **Fixed (batch 8 caching + batch 14 batching)** — `all=true` sends one `PacketShellList` (appended discriminator id 10) and nothing for an empty roster |
| PERF-9 | Storage polls redstone and power every tick even when empty and unowned | `TileEntityShellStorage.java:106-150` | ✅ **Fixed (batch 7)** — unowned units return before the power block |
| PERF-10 | Constructors fire a 6-neighbour state notification every 2 s forever, including at 100 % | `TileEntityShellConstructor.java:56-62` | ✅ **Fixed (batch 7)** — notify only while progress is below the requirement |

### Client-side hot paths

| ID | Finding | Location | Cost model |
|---|---|---|---|
| PERF-11 | One full player-entity render (plus lighting enable/disable and `hideGUI` toggle) per shell per frame in the radial | `TickHandlerClient.java:359-368, 642-720` | ⚠️ **Partly fixed (batch 18)** — `hideGUI` and the color-material/alpha-test GL state are hoisted out of the per-shell loop; the per-shell player-entity render itself remains deferred (needs an avatar texture cache) |
| PERF-12 | Per-shell GL state churn and a separate textured draw call for HUD text/icon | `TickHandlerClient.java:477-537, 579-640` | ⚠️ **Partly fixed (batch 18)** — all home icons draw in one batched Tessellator pass with one texture bind; per-shell label text draws remain |
| PERF-13 | `ModelPixel.renderLimb` issues ~1,200 matrix push/pops and ~4,700 `Random` calls per entity per frame | `client/model/ModelPixel.java:212-293` | ✅ **Fixed (batch 17)** — lazy per-pixel jitter/shatter factor arrays (0 Random calls on warm frames; rebuilt if `rand` is replaced); matrix counts pinned by test |
| PERF-14 | Skin restitching (4 `BufferedImage`s) and 4 texture uploads happen on the render thread inside `doRender` | `client/render/RenderShellDestruction.java:39-118` | ⚠️ **Partly fixed (batch 17)** — skin caches are bounded/cleared (see PERF-17); the render-thread restitch/upload itself remains deferred (needs async texture pipeline, no headless oracle) |
| PERF-15 | Construction-progress render allocates and randomly removes from list copies every call, in both render passes | `client/model/ModelShellConstructor.java:380-395, 406, 437` | ✅ **Fixed (batch 17)** — fixed reusable scratch index arrays and in-place selection (0 per-frame list/iterator allocations); golden model structure unchanged |
| PERF-16 | Every `EntityShellDestruction` allocates its own `ModelPixel` (~1,280 `ModelRenderer`s) | `client/entity/EntityShellDestruction.java:25, 37` | ✅ **Fixed (batch 17)** — one `RenderShellDestruction.SHARED_MODEL` used by the renderer; the per-entity `model` field is gone |
| PERF-17 | Skin caches are unbounded and GL textures are never deleted or cleared on disconnect | `RenderShellDestruction.java:25-26, 113-118` | ✅ **Fixed (batch 17)** — LRU caches bounded at 16 entries, evicted/cleared texture ids deleted through an overridable seam, `clearSkinCaches` wired to disconnect/unload |
| PERF-18 | Treadmill spawns particles on up to 100 % of client ticks | `TileEntityTreadmill.java:126-145, 309-347` | ✅ **Fixed (batch 16)** — client particle rolls run every 2nd tick (`PARTICLE_ROLL_INTERVAL`), halving spawns at the same per-roll probability |
| PERF-19 | WAILA body rebuilds a `DecimalFormat` and translated strings per frame while hovering | `client/HUDHandlerSync.java:35-95` (alloc at `:82`) | ✅ **Fixed (batch 8)** — one static formatter |

### Verified-clean (do not re-investigate)

- `TickHandlerClient.worldTick` has a proper `Phase.END` guard and a world-time guard before the per-shell loop — no per-frame world scan.
- `updateZoom` early-returns on `zoomTimer > -10`, so its `Math.pow` block is not a per-frame cost.
- `ModelTreadmill`, `ModelShellStorage` and both TESRs hold a single model instance — no per-frame model construction there.

### Top five by expected impact

1. **PERF-1** — one bad `contains()` makes every client cost scale with the square of the shell count.
2. **PERF-2** — the only quadratic term that grows with base size; a 10-line fix.
3. **PERF-4 + PERF-5** — always-on per-block work on the two most numerous blocks.
4. **PERF-6 + PERF-8** — bandwidth and login latency that scale with inventory size.
5. **PERF-11** — the largest single client cost while the menu is open.

---

## 4. Refactoring, duplication, and dead code

### 4.1 Verified dead code (grep evidence in the audit log)

| ID | Item | Location | Verification |
|---|---|---|---|
| REF-1 | `animationTime` constant, never read | `TileEntityDualVertical.java:54` | ✅ **Deleted (batch 3)** |
| REF-2 | `ModelShellStorage.renderPlayer(float,float)` — zero callers, not a `ModelBase` override | `client/model/ModelShellStorage.java:329` | ✅ **Deleted (batch 3)** |
| REF-3 | Four `if`/`else` blocks computing write-only locals (`var31`, `var10000`, …) | `client/model/ModelPixel.java:36-40, 64-68, 92-96, 116-120` | ✅ **Deleted (batch 3)** |
| REF-4 | Empty `serverAboutToStart` handler and its only import | `common/Sync.java:230` | ✅ **Deleted (batch 3)** |
| REF-5 | Duplicate `setup` override, character-identical to the base | `TileEntityShellConstructor.java:110-115` | ✅ **Deleted (batch 3)** |
| REF-6 | Redundant `this.resync = true` after `super.readFromNBT` | `TileEntityShellConstructor.java:138`, `TileEntityShellStorage.java:185` | ✅ **Deleted (batch 3)** |

The following were checked and are **not** dead, so nobody deletes them: `TeleporterShell.dimension` (asserted by tests), `CommonProxy.initTickHandlers()` (asserted by `CommonProxyTest:197`), all 9 textures (all registered), all 51 `en_US` keys (all have producers).

### 4.2 High-value refactors

| ID | Refactor | Why | Blast radius | Effort |
|---|---|---|---|---|
| REF-7 | **Collapse the shell models into a `ModelShellBase`** — 49 identical lines of `base`/`ceiling`/skirt renderers plus three byte-identical `setRotation` copies | ~120 duplicated lines; the door animation math is currently three copies that can drift | ✅ **Done (batch 6)** — golden hashes unchanged | M |
| REF-8 | **Extract the radial selection into a pure function** (`pick(shells, deltaX, deltaY, lockedStorage, allowCrossDim, currentDim)`) | The same 25 lines exist in `EventHandler:81-115` and `TickHandlerClient:321-352`, including BUG-2 twice | ✅ **Done (batch 1)** as `RadialMenuSelection` | M |
| REF-9 | **Name the resync sequence** — replace the `60/40/30/25/0/-10` cascade with constants and per-step hooks (`onResyncTick60`, `onOccupied`), removing four `getClass() == …` casts | 230-line method; the hardest code in the mod to reason about, and the one with no tests | ✅ **Done (batch 6)** — `RESYNC_*` + `onResync*`; assertions unchanged | L |
| REF-10 | **Move block game logic onto the tile entities** — `onBlockActivated` is 171 lines doing three unrelated jobs, `breakBlock` is 143 lines | `BlockDualVertical` has 34 `instanceof` checks and reaches into `latchedEnt` directly; one `getShellAt()` helper replaces 5 copies of the "look at `y±1` and cast" block | ✅ **Done (batch 14 + 15)** — `getShellAt`/`getPair`/`resolveBottomShell` helpers, `onActivated`/`onBroken`/`onRemovedByPlayer`/`onBrokenServer`/`broadcastShellDeath` on the TEs, block reduced from 721 to 396 lines as a dispatcher; block suite + gameTest green | L |
| REF-11 | **Shared energy-handler base** for the three powered TEs (`receiveEnergy` differs only in the cap) | Three copies of `extractEnergy`/`getEnergyStored`/`getMaxEnergyStored`/`canConnectEnergy` | ✅ **Done (batch 14)** — `EnergyHandlerBase` provides the three zero-returning methods plus `canConnectEnergy` via `isConnectionBlocked()`; `@Optional.Interface` stays on the concrete classes and the base references no `cofh.*` type | M |
| REF-12 | **De-duplicate the pixel-cube builders** in `ModelPixel` | Four copy-pasted loops, each containing REF-3's dead blocks; ~70 lines removed | ✅ **Done (batch 6)** — `buildPixels(...)`; golden hash unchanged | S/M |
| REF-13 | **Packet helpers, not a packet base class** — `writePos`/`readPos` helpers only | 10 classes of `writeInt`/`readInt` mirror, but the byte order is load-bearing; moving `PacketZoomCamera.readFrom`'s side effects into `execute` is the real win | ✅ **Done (batch 10 + 15)** — `PacketZoomCamera` decode is pure, and `PacketBuf.writePos`/`readPos` (immutable `Pos`) is used by `PacketShellDeath`, `PacketPlayerEnterStorage`, `PacketZoomCamera`, `PacketSyncRequest`, `PacketShellState`/`PacketShellList`; byte lengths unchanged | M |

**Hard constraint for any packet refactor:** `writeTo`/`readFrom` field order and types must not change. Matching mod versions do not protect existing worlds, and the discriminator id is the array index in `CommonProxy:62-66`, so appending is safe but reordering or inserting renumbers the protocol (ARCH-7).

### 4.3 Mechanical cleanup (one batchable commit)

- Delete REF-1..REF-6. — ✅ **done (batch 3)**.
- **REF-14** `getFacingYaw()` for the 18 copies of `(face - 2) * 90.0F` (7 files). — ✅ **done (batch 6)**.
- **REF-15** `markPairForUpdate()` for the ~10 duplicated `markBlockForUpdate(x,y,z)` + `markBlockForUpdate(x,y+1,z)` pairs, and `notifyBlockUpdate()` for the 8 `func_147453_f` calls. — ✅ **done (batch 6)**.
- **REF-16** Kill the decompiler residue in `BlockDualVertical.breakBlock` — `EnumMap var28`, `PacketShellDeath var29`, `double var30/31/32`, `var10000/var10001/var10005…` (`:528-566`). — ✅ **done (batch 3)**.
- **REF-17** Metadata magic numbers `0/1/2` → `BlockDualVertical.META_*` constants; used in four places (`createTileEntity`, `ItemSyncBlockPlacer`, `RenderBlockPlacerItem`, `getPickBlock`). Values must not change. — ✅ **done (batch 5)**.
- **REF-18** Raw types → generics: `ShellState implements Comparable<ShellState>`, `ImmutableSet<ChunkCoordIntPair>`, `Map<Class<? extends EntityLiving>, Integer>`, `Class<?>[]` in `CommonProxy`. — ✅ **done (batch 5 + 7)**: the first three; `Class<?>[]` is impossible against the `Class<? extends AbstractPacket>...` varargs signature, so that one stays as-is by necessity.
- **REF-19** `TileEntityTreadmill.sendRFEnergyToNearbyDevices` is `private`; make it package-private for tests. — ✅ **done (batch 2)**.

### 4.4 Naming and structure

| ID | Item | Note |
|---|---|---|
| REF-20 | `client/HUDHandlerSync` is a **WAILA provider**, not an HUD handler | ✅ **Renamed (batch 8)** to `client/integration/WailaShellProvider`; the IMC payload and its resolving test were updated atomically |
| REF-21 | `common/item/ItemPlaceholder` is the **Sync Core** item | ✅ **Renamed (batch 10)** to `ItemSyncCore` / `Sync.itemSyncCore`; unlocalized name, registry id and lang key untouched |
| REF-22 | `TileEntityDualVertical` is the shell base, but `TileEntityTreadmill` is equally dual-vertical and does not extend it | ✅ **Accepted (batch 16)** — the asymmetry is documented on `TileEntityDualVertical` (treadmill shares only `EnergyHandlerBase`; renaming would change the public `SyncStartEvent#getShell()` type) |
| REF-23 | `ModelTreadmill.foorFront` | ✅ **Renamed (batch 3)** to `footFront` |
| REF-24 | `TileEntityShellStorage.prevPlayerName` | ✅ **Renamed (batch 10)** to `renderedPlayerName` with a javadoc; no NBT key or behaviour change |

### 4.5 Anti-patterns worth one deliberate pass

- **Client classes imported into `common` tile entities.** `TileEntityDualVertical:4` imports `AbstractClientPlayer` and calls skin APIs from `updateEntity`; `TileEntityTreadmill:6-9` imports `Minecraft` and two FX classes. Safe only by lazy constant-pool resolution — and the reason these TEs cannot be tested headless. Moving them behind a proxy hook is also the test seam in §7.5.
- **`Sync.proxy.tickHandlerClient` reached 92 times across packages**, 17 of them from inside `TickHandlerClient` itself. That single static is why client state is untestable and why `PacketTestSupport` has to construct a real tick handler.
- **`BlockDualVertical.renderPass` is a mutable static render channel** written by the TE and read by the TESR, and never reset between tests. Make it a TE field.
- **`DamageSource.outOfWorld.damageType` string swapping** in three places (BUG-6). One `withDamageType(String, Runnable)` helper at minimum.
- **Reflection where Forge has an API**: ~~`ChunkLoadHandler:91-97` clears `Ticket.requestedChunks` to defeat chunk loading; `RenderShellDestruction` reflects `bufferedImage` to re-stitch skins.~~ Both are gone: the `ChunkLoadHandler` hack was deleted in batch 2, and the skin accessor became a mixin accessor in batch 9. `ReflectionPolicyTest` now fails the build if production sources reintroduce reflection or ASM.

---

## 5. Architecture, API, and compatibility

### 5.1 Optional-mod integration — two integrations were dead ✅ **High — FIXED (batch 1)**

```java
// Sync.java:222-224
FMLInterModComms.sendMessage("AppliedEnergistics", "movabletile",
    "sync.common.tileentity.TileEntityDualVertical");          // actual: com.mrfuzzihead.sync.common.tileentity...
FMLInterModComms.sendMessage("AppliedEnergistics", "movabletile",
    "sync.common.tileentity.TileEntityTreadmill");
FMLInterModComms.sendMessage("Waila", "register",
    "sync.client.HUDHandlerSync.callbackRegister");             // actual: com.mrfuzzihead.sync.client.HUDHandlerSync
```

All three payloads use the **pre-port package** (`sync.*`), which no longer exists (`find src -type d -name sync` → only `com/mrfuzzihead/sync`). Consequences:

- **WAILA tooltips never appear.** Waila resolves the class by name; `sync.client.HUDHandlerSync` cannot be loaded. Every WAILA key and every line of `HUDHandlerSync` is unreachable at runtime, and the 112 lines of formatting logic are excluded from coverage.
- **AE2 cannot move the tile entities.** `movabletile` takes a class name; for AE2 this simply does not match, so the blocks are treated as immovable instead of graying out cleanly.

**Fix:** qualify the names from `Class.getName()` instead of string literals (`HUDHandlerSync.class.getName() + ".callbackRegister"`, `TileEntityDualVertical.class.getName()`), so a future repackage cannot break them again. Add a game test that asserts the IMC strings resolve (TEST-16).

### 5.2 The documented modder API does not work ✅ **High — FIXED (batch 1)**

`@Mod(modid = "sync")`, but `README.md:71-83` instructs third parties to `FMLInterModComms.sendMessage("Sync", "treadmill", "…")`. FML stores runtime messages in a map keyed by the target **modid** and pops them with `container.getModId()` — an exact, case-sensitive match. `"Sync"` is enqueued and never delivered; FML logs nothing useful.

So the entire modder-facing extension point, as documented, is a no-op. Every mod author who follows the README will report "it doesn't work" and be right.

**Fix:** publish `"sync"` as canonical in the README (with a corrected example), accept the legacy casing if FML ever changes, and log at `IMCEvent` time when zero treadmill messages arrived so the failure is visible.

### 5.3 API design

| ID | Finding | Severity | Effort |
|---|---|---|---|
| ARCH-3 | `SyncStartEvent` is not `@Cancelable`, is posted **after** the state is mutated, exposes live mutable NBT references, carries no dimension or tile entity, and has no javadoc | ✅ **Fixed (batch 7)** — cancelable, pre-mutation, copied tags, shell + dimension, javadoc | M |
| ARCH-4 | The only programmatic API is the string IMC; no typed `registerTreadmillEntity`, no shell query, no "is player mid-sync" | ✅ **Fixed (batch 7)** — `SyncAPI.registerTreadmillEntity/powerFor/isRegistered/registry` | S |
| ARCH-5 | IMC payload validation: accepts negative power, non-`EntityLiving` classes, and exact-class matching only (a subclass of a registered animal is rejected) | ✅ **Fixed (batch 1 + 7)** — validated IMC; superclass walk accepts registered base classes | S |

For ARCH-3, the fix is to post a `@Cancelable` event *before* `setPlayerNBT`/`occupied`/`syncing`/`syncInProgress`, add `getShell()` and `getTargetDimension()`, and hand listeners `(NBTTagCompound) tag.copy()` so they cannot corrupt the shell's stored inventory.

### 5.4 Lifecycle and load order

| ID | Finding | Severity |
|---|---|---|
| ARCH-6 | **The shell registry is memory-only.** No `WorldSavedData` anywhere; `playerShells` is populated only from *ticking* TEs. A shell in an unloaded chunk is invisible to `getClosestRespawnShell`, and a lost chunk ticket means the player's extra life silently disappears | ✅ **Fixed (batch 11 + 12)** — versioned `ShellRegistryData` in the overworld `MapStorage`, recorded on add/remove, loaded on world load; `/sync list` shows unloaded shells and `/sync reset` repairs them offline. `getClosestRespawnShell` now restores persisted shells whose chunk is unloaded (loads that chunk, re-registers the live unit, rejects records whose block is gone or changed owner) and honors the dimension blacklist; unloaded worlds are skipped rather than loaded | High |
| ARCH-7 | Packet discriminator ids are array positions — inserting/reordering a class renumbers the protocol | ✅ **Fixed (batch 8)** — order documented and pinned by a test | Medium |
| ARCH-8 | Block/item/TE registry names and metadata are load-bearing, unversioned, and untested | ✅ **Fixed (batch 8)** — constants with "do not rename" comments, values pinned by tests | Medium |
| ARCH-9 | Config is read through two mechanisms (`getInt` vs `getSessionInt`); only four options are synced, so client and server disagree on `ratioRF`, `shellStoragePowerRequirement`, `allowChunkLoading`, `crossDimensionalSyncingOnDeath`, … | ✅ **Fixed (batch 13)** — `PacketSession` appends `count` + `(name, int)` for every integer session property (legacy four-int prefix preserved; 16-byte old-server payloads still apply the prefix; a non-client side drains the tail without mutating session state). The client-executed TE reads (`ratioRF`, `shellStoragePowerRequirement`) now use `getSessionInt`; server-side reads keep using the authoritative local config. | Medium |
| ARCH-10 | Optional deps are `compileOnly` but not all use sites are guarded: Morph calls are guarded by a boolean only (works today because the signatures are primitives, fragile tomorrow), Waila has no `@Optional.Interface`, and `@Mod(dependencies=…)` lacks `after:Morph` | ✅ **Fixed (batches 8 + 10)** — `after:Morph`, Waila `@Optional.Interface`, and both Morph calls go through `MorphCompat` `@Optional.Method(modid = "Morph")` helpers | Low |

**ARCH-6 is the largest single architectural gap** and the reason "extra life" cannot be trusted: the feature depends on a global map that is rebuilt by ticking tile entities and cleared on server stop. A per-dimension `WorldSavedData` (player, position, dimension, type, home flag, NBT `version` from day one) would make the registry authoritative, make death-time lookup independent of chunk loading, and make admin tooling possible. Effort L, and it is the prerequisite for FEAT-1.

### 5.5 World and save compatibility

- **Golden rule for the refactor branch:** do not change any of these without a migration —
  `Sync_TEShellConstructor|Sync_TEShellStorage|Sync_TETreadmill` (`CommonProxy:59-61`), block name `Sync_ShellConstructor`, metadata `0/1/2`, NBT keys in the four TEs, packet field order and discriminator order.
- The NBT schema is otherwise additive-friendly: no lists of unknown types, no renamed keys, no version tag. Adding one now (an `int` `DataVersion`) is cheap insurance and belongs with ARCH-6.
- FML's default remote-version handshake (BUG-15; `acceptableRemoteVersions` is left unset) is the join-time gate, and it is unrelated to the wire format, which is unforgiving.

### 5.6 Build, CI, and packaging

| ID | Finding | Severity |
|---|---|---|
| ARCH-11 | The `game-test.yml` header claims `-DgameTest=true` and "the JaCoCo agent attached"; neither is true — `addon.gradle.kts` reads `project.hasProperty("gameTest")`/task names and deliberately does **not** instrument the game run | ✅ **Fixed (batch 4)** — header rewritten | Medium (misleading docs) |
| ARCH-12 | `gameTestServer` is an empty `DefaultTask` whose only content is a conditional `dependsOn(runServer)`; `check` compiles the game-test source set but never runs it | ✅ **Fixed (batch 4)** — timeout, `gameTestVerify`, artifact staging | Medium |
| ARCH-13 | `jitpack.yml` is a two-line stub: GTNH/RFG needs `install: ./gradlew publishToMavenLocal` and a JDK pin, otherwise JitPack produces nothing | ✅ **Fixed (batch 8)** — `jdk: openjdk17` + `publishToMavenLocal`, pinned by a test | Medium |
| ARCH-14 | `api("curse.maven:iChunUtil…")` is published to consumers who cannot resolve a CurseMaven coordinate; the scope is right, the repository is not | ✅ **Fixed (batch 13)** — no public API type references iChunUtil, so the dependency is now `implementation` and the CurseMaven coordinate no longer leaks onto consumers' compile classpath | Low |
| ARCH-15 | `mcmod.info` declares `requiredMods: []` and `useDependencyInformation: false` despite a hard iChunUtil requirement; `curseForgeProjectId`/`modrinthProjectId` are empty | ✅ **Fixed (batch 8)** — `requiredMods: ["iChunUtil"]`, `useDependencyInformation: true` (project ids remain empty) | Low |
| ARCH-16 | `ModVersionChecker` hardcodes `"4.0.1"` while the jar version comes from `Tags.VERSION` | ✅ **Fixed (batch 11)** — reports `Tags.VERSION` | Low |

---

## 6. Features worth building

Each item names the problem it solves. Ordered by (value ÷ effort).

| ID | Feature | Problem it solves | Effort |
|---|---|---|---|
| FEAT-1 | **Persistent shell registry** (`WorldSavedData`, versioned) | ✅ **Built (batch 11 + 12)** — records survive restarts, unloaded chunks stay visible, offline reset works, and death-time selection restores an unloaded shell | L |
| FEAT-2 | **Admin tooling**: `/sync list <player>`, `/sync reset <player>`, `/sync free` | Today `/sync clear` cannot fix a shell stuck mid-sync, cannot act on an offline player, and leaves the TE's `syncing`/`occupied` flags set (the only escape from SEC-3's limbo bug) | ✅ **Built (batch 7)** — list and reset, perm 4, offline-safe | M |
| FEAT-3 | **Config that packs actually need**: `dimensionBlacklist`, removable/blacklisted treadmill entities, `keepInventoryOnSync` | ✅ **Built (batch 12)** — comma-separated dimension ids and FQCN treadmill classes (subclasses included), `keepInventoryOnSync`; server-authoritative reads in `PacketSyncRequest`, `SyncAPI.powerFor`, the respawn selection and `onResyncSnapshot` | M |
| FEAT-4 | **Typed API + `package-info`**: `SyncAPI.registerTreadmillEntity(Class<? extends EntityLiving>, int)` with the IMC as a thin adapter | ✅ **Built (batches 7 + 11)** — typed API plus package javadoc and a README pointer | S |
| FEAT-5 | **`/sync` diagnostics** (part of FEAT-2): dump `resyncPlayer`, `canSavePlayer`, `syncing`, ticket state for a block | Debugging a "stuck in limbo" report currently requires reading NBT in an NBT editor | ✅ **Built (batch 7)** — the list line carries coords, dim, type, home, progress and the state flags | S |
| FEAT-6 | **Finish or delete the 10 stub locales**; add the missing `reduceHealthOnDeathSync` keys to all 17 files | ✅ **Fixed (batch 13)** — the 13 stub locales were deleted (Forge falls back to `en_US`), and `de_DE`, `es_ES`, `ko_KR`, `ru_RU` were completed to exact key parity (66 keys); `LangFileTest` now enforces full key-set parity. | S |
| FEAT-7 | **Home-shell UX**: show the home marker in the radial list (it exists in the tooltip only), and a "no shells available" message when the radial opens empty | ✅ **Built (batch 16)** — `RadialMenuSelection.displayName` prefixes `[Home] ` and falls back to coordinates for blank names; `PacketPlayerEnterStorage` sends `chat.sync.radial.empty` instead of opening an empty radial | S |
| FEAT-8 | **Waila: show whether a shell is mid-sync and who is inside it** | ✅ **Built (batch 10)** — a toggleable state line (syncing/occupied/idle + live countdown tick); owner and active already shown | S |
| FEAT-9 | **Client-side preview of the destination chunk** (or at least a confirmation when the destination chunk is unloaded) | ✅ **Built (batch 16 + 18)** — missing target world/shell warns `chat.sync.targetUnavailable`; an unloaded destination chunk now requires a two-step confirmation: unconfirmed requests receive `PacketSyncConfirm` (id 11), the client arms a 5 s pending confirmation (`SyncConfirmation`, prompts `chat.sync.confirmChunkUnloaded`), and the next request for the same target carries `confirmed = true` (appended to `PacketSyncRequest`, legacy 32-byte payloads decode as unconfirmed) and syncs with the `chat.sync.targetChunkUnloaded` warning | M |

Not recommended: achievements, a GUI config screen (iChunUtil already provides one), or extra block variants. They add surface without retiring risk.

---

## 7. Growing automated test coverage across all three harnesses

### 7.1 Baseline coverage map (measured before implementation; see the implementation log for current numbers)

| Package | Exec. lines | Line | Branch | What is actually pinned today |
|---|---|---|---|---|
| `common/tileentity` | 722 | 53.2 % | 41.4 % | Treadmill power/latch (strong), constructor progress; **`TileEntityShellStorage.updateEntity` and the whole `resyncPlayer` loop are at zero** |
| `common/packet` | 302 | 73.8 % | 44.6 % | All 10 codecs round-trip; `PacketSyncRequest.execute` exhaustive. Denominator includes ~60 `@SideOnly(CLIENT)` lines that cannot run headless |
| `common/core` | 377 | 75.3 % | 50.2 % | Death/respawn selection, damage/pickup cancellation, login/logout, chunk-ticket lifecycle, `CommandSync` 100 % |
| `common/block` | 356 | 43.8 % | 32.8 % | Geometry, collision, `isSideSolid`, 3 `breakBlock` paths, comparator, treadmill activation. **`removedByPlayer`, shell creation, enter-storage and shell-death `breakBlock` are untested** |
| `common/item` | 88 | 93.2 % | 63.1 % | Placement, retry-one-down, floor checks, facing, icons |
| `common/shell` | 80 | 98.8 % | 97.9 % | Registry, chunk-loader wiring, packet emission, ordering |
| `common` (`Sync`) | 100 | **2.0 %** | 0 % | Lifecycle, IMC parsing, `mapHardmodeRecipe`, shutdown cleanup: **nothing** |
| `api`, `creativetab` | 10 | 100 % | — | Done |

**Excluded entirely: `client/**` = 3,004 LOC (41.7 % of production).** That exclusion hides three different things:

- **Legitimately untestable** — `client/model/**` (1,504 LOC), `client/render/**` (553), `EntityShellDestruction` (74). 2,131 LOC, correctly excluded.
- **Real logic in a client coat** — `client/core/TickHandlerClient` (723 LOC): radial filtering, the zoom timer state machine (`zoomTimer` 60/0/−10 plus a 100-tick timeout), `lockTime`, stale-lock detection, `refusePlayerRender` decay. Excluded not because it is trivial but because it calls `Minecraft.getMinecraft()` 40+ times.
- **Trivially testable, wrongly excluded** — `client/HUDHandlerSync` (112 LOC): pure `StatCollector` + `DecimalFormat` assembly. Its 0 % is a measurement artifact.

### 7.2 Bucketing the 815 uncovered lines

| Bucket | Lines | Share | Examples |
|---|---|---|---|
| **Risky and reachable headless** | ~560 | **69 %** | `resyncPlayer` state machine, storage occupancy, `removedByPlayer`, shell-death `breakBlock`, shell creation, enter-storage, `Sync.processIMC`, hostile sync requests |
| Risky but genuinely game-bound | ~185 | 23 % | packet `handleClient()` bodies, `onKeyEvent`, `onRenderPlayer`, `TickHandlerClient`, particles |
| Not worth testing | ~70 | 9 % | config-property declaration plumbing, remaining accessors |

Conclusion: **92 % of the gap is worth closing and 69 % of it needs no game.** The right framing for the team is not "we need more tests" but "we need two specific state machines covered".

### 7.3 Unit tests — highest ROI first

#### A. The resync state machine (biggest win in the repo)

`TileEntityDualVertical.updateEntity:71-300` is ~120 uncovered lines that turn a dead player into a live one. It is testable headless; the only blocker is the FML player-lookup chain, and `ChunkLoadHandlerTest` already demonstrates the recipe (seed `Loader.instance`, `mockStatic(FMLCommonHandler.class)`, chain to a mock `ServerConfigurationManager`).

New `TileEntityDualVerticalResyncTest` (~7 tests):

| Test | Setup | Assertion |
|---|---|---|
| `resyncCountsDownAndRemovesTheShellAtZero` | `resyncPlayer = 1`, bottom half, server side | `resyncPlayer == 0`; `ShellHandler.removeShell` invoked; storage subclass ends `occupied` |
| `resyncAtMinusTenMarksTheStorageOccupied` | `resyncPlayer = -10` | `occupied == true` |
| `resyncAtSixtyTeleportsWithinTheSameDimension` | player dim 0, world dim 0 | `setLocationAndAngles(x+0.5, y, z+0.5, (face-2)*90, 0)`, `fallDistance == 0`, **no** transfer, `PacketZoomCamera(zoom=true)` |
| `resyncAtSixtyTransfersAcrossDimensions` | player dim 0, world dim −1 | capture the `TeleporterShell` argument and assert its target coordinates |
| `resyncRevivesADeadPlayerBeforeTeleporting` | `player.isEntityAlive() == false` | `setHealth(20)`, `isDead == false`, `extinguish()` |
| `resyncAtThirtyRestoresKeepInventory` | `playerNBT` pre-seeded with `"Inventory"` (this skips the unmockable `new EntityPlayerMP` path) | `readFromNBT`, `PacketNBT` sent, game rule restored, gamemode initialized |
| `resyncAtTwentyFiveClearsSyncInProgress` | name registered | entry removed |

Two bug-pinning tests that **fail today** and are worth more than the rest:

- `failedSyncDoesNotLeaveKeepInventoryDisabled` — stub `clonePlayer` to throw, assert the rule was still restored (BUG-5).
- `constructionDamageRestoresTheDamageTypeOnThrow` — stub `attackEntityFrom` to throw, assert `DamageSource.outOfWorld.damageType` is back to `"outOfWorld"` (BUG-6).

Not feasible headless: the `new EntityPlayerMP(...)` / `clonePlayer` path (tick 30 without a pre-seeded `"Inventory"`). Do not build a mock tower for it — §7.4 covers it in-game.

#### B. Shell storage occupancy

`TileEntityShellStorage.updateEntity` is 0 % of its 78 lines and decides whether a player *has* an extra life. Extend the existing suite with six tests: clear occupancy when the player is gone; keep it inside the radius and clear it outside; register on power, deregister on redstone cut; mirror the bottom half onto the top; complete `vacating` on occupation timeout.

#### C. `BlockDualVertical` — the matrix is already covered; five real gaps

Do **not** propose a metadata × half × direction × sneaking matrix: `BlockDualVerticalTest` (515 lines, 26 tests) already covers the mapping, bounds, collision boxes for all door states, `onNeighborBlockChange` (opaque/non-opaque/top/treadmill), three `breakBlock` paths, `getPickBlock`, comparator scaling and `isSideSolid` for all faces.

What is genuinely missing, in value order:

1. `onEntityCollidedWithBlock` **enter-storage happy path** — the primary entry into the radial menu, currently untested (needs `mockStatic(PacketHandler)`).
2. `removedByPlayer` — pair removal, item drop with the right metadata, ownership warning, creative suppression (0 % today).
3. `onBlockActivated` constructor naming/damage and creative refill (the branch that actually creates a shell).
4. `onBlockActivated` storage with name tag / bed.
5. `breakBlock` shell-death path (`FakePlayer` inventory dump + `PacketShellDeath`) and the sync-fail window (`resyncPlayer` 25–120). If `new FakePlayer((WorldServer) world, …)` fights the mock, move it to §7.4.

Expected yield: block package 43.8 % → ~65 % line, 32.8 % → ~50 % branch, and these are exactly the paths where a dupe or a lost inventory would show up.

#### D. `Sync` lifecycle (2 % → most of it)

- IMC parsing: valid message registers; three malformed forms (`"a:b:c"`, `"Class:notanint"`, `"no.such.Class:4"`) leave the map untouched and warn with the sender; `EntityPlayer` is refused.
- `serverStopped` clears all three registries (and pin the intentional asymmetry: Forge releases tickets at world unload).
- `serverStarted` maps `hardcoreMode` 0/1/2 × hardcore world into the session value (static-mock `DimensionManager.getWorld(0)`).

#### E. Packets — what actually remains

Round-trip tests already exist for 8 of 10 codecs; do not re-add them.

1. **Byte-length property test across all ten** — `writeTo`, `readFrom`, `assertEquals(0, buffer.readableBytes())`. This **fails for `PacketShellState` with a constructor today** (BUG-9): turn the pinned comment into a decision and fix the asymmetry.
2. **Deterministic fuzz loop** (fixed seed, 1,000 tuples per packet, including `Integer.MIN/MAX`, `NaN`, `±Infinity`, empty and 200-char strings) asserting field-by-field round-trip. Two hours, no new dependency, and it is what catches the classic "added a field with a mismatched write/read order" bug.
3. **Hostile-but-well-formed values into `PacketSyncRequest.execute`** — wrong world, self-sync, `Integer.MAX_VALUE` coordinates.
4. **One documenting test for a truncated buffer** (asserts netty's exception), not a suite: there is no Sync code on the framework decode path.
5. `PacketUpdatePlayerOnZoomFinish.execute` — the "you arrived in the new body" commit point, currently 7 uncovered lines.

#### F. Small but real (each ~10 minutes)

- `powerOutput()` returns 0 for a latched class that is not in the map (fails today, BUG-7).
- `rfBuffer` does not advance when `powReceived == 0` (pins that the `NaN` comparison is intentional).
- `generateShowableEquipTags` / `addShowableEquipToPlayer` round trip — the only code that renders "what is in that shell".
- `EventHandler.onClientConnect` resets all seven tick-handler fields (no Minecraft dependency at all).
- `onMouseEvent` clamping/cancellation and `onRenderGameOverlayPre` (cheap, real logic).
- Do **not** unit-test `onKeyEvent` or `onRenderPlayer` — they need a live `Minecraft`, a world and GL. The radial math they duplicate is covered via REF-8's extracted function.

### 7.4 In-game (gameTest) expansion

#### What the harness does today, and why it cannot answer the important questions

`ServerGameTests` (508 lines) runs `runAll()` once at `FMLServerStartedEvent`, on the server thread, **with no tick in between** — the class javadoc says so explicitly. Every check is therefore synchronous: registries, TE mappings, recipes, config session, `mapHardmodeRecipe` idempotence, one in-memory NBT round trip, registry add/remove, `/sync` registration, IMC defaults, channel count.

That is a good smoke test and a poor integration test. It never observes **time**, and **there is no player in the world during the run**, so:

- no `resyncPlayer` countdown,
- no construction progress or treadmill power,
- no death → resync or hardcore rescue,
- no dimension transfer,
- no chunk ticket across a real chunk lifecycle,
- no save → restart → load,
- and `ShellHandler.playerShells` has never contained a shell belonging to a real `EntityPlayerMP` in a real server.

#### The infrastructure change that unlocks everything

Replace the single `FMLServerStartedEvent` shot with a **tick-driven step queue**: a `ServerTickEvent` handler that advances one step per *server tick count delta* (never wall-clock sleeps), each step declaring a readiness precondition (`while (!world.getChunkProvider().chunkExists(x,z))`), with a hard tick budget (~1,200 ticks per scenario) and a diagnostic failure line. Add a `ScriptedPlayer` helper that creates a genuine `EntityPlayerMP` through `ServerConfigurationManager` (or a `FakePlayer` with an explicit capability profile) so the shell registry and `LivingDeathEvent` see the real path.

#### Scenarios worth adding (all deterministic, all server-only)

| Scenario | How to drive | Deterministic assertion |
|---|---|---|
| **Save → stop → restart → load** | Phase A places a storage, sets owner/name/home, registers the shell, writes a marker file, then shuts down. Phase B (second boot) loads the chunk and asserts. | Reloaded TE has the same owner/name/home, the NBT marker survives, and `playerShells` is populated from the reloaded TE |
| **Treadmill with a real `EntityPig`** | Spawn a pig, place both halves and a constructor beside them; assert over N ticks | `powerOutput()` increases monotonically, `timeRunning` clamps at 12000, constructor progress advances by exactly Σ `powerAmount()` |
| **Manual sync, two players** | Two `EntityPlayerMP`s; drive `new PacketSyncRequest(...).execute(Side.SERVER, alice)` directly (that is the real handler) | Alice moved, `syncInProgress` populated, Bob untouched, `SyncStartEvent` observed |
| **Death → resync** | `alice.attackEntityFrom(DamageSource.magic, Float.MAX_VALUE)`, then tick | health restored, `isDeathSyncing` cleared, position at the shell, inventory from the snapshot, `syncInProgress` empty, **`keepInventory` gamerule unchanged afterwards** |
| **Hardcore death** | Hardcore world info + restart so `serverStarted` resolves `hardMode` | player is not abandoned; shell rescue completes; world still hardcore |
| **Chunk unload/reload mid-construction** | Constructor at a far chunk, 50 % progress, `allowChunkLoading = true`, force unload then load | ticket still forces the chunk, progress survived, registration still present |
| **Block break during construction / while syncing** | Harvest with the correct tool; repeat with a `syncing` storage | one item drop with the right metadata, registry entry gone, `getClosestRespawnShell` returns null, `FakePlayer` dump path exercised |
| **Cross-dimension round trip** | Sync to a nether shell and back | position within 1 block, feet block replaceable, and inventory/slot content **bit-for-bit equal** (`ItemStack.areItemStacksEqual` across the inventory) — the assertion a dupe breaks |

#### Runtime budget and failure output

Each scenario is ≤ 1,200 ticks (60 s of simulated time); the whole suite is ~8–10 minutes plus ~2 × boot for the restart scenario. The CI job allows 40 minutes.

- Log through log4j (`LogManager.getLogger("SyncGameTest")`), **not `System.out`** — `System.out` is not reliably routed into `logs/latest.log`, which is what the workflow greps.
- Failure format: `[SYNC-GAMETEST] FAIL <scenario>/<step> expected=… actual=… at=x,y,z dim=id tick=n` + stack trace.
- Summary: `[SYNC-GAMETEST] <pass>/<total> checks passed (scenarios: n, ticks: n)`.
- Exit via `FMLCommonHandler.exitJava(failures == 0 ? 0 : 1, false)` (already the pattern) — `System.exit` on the server thread skips server stop and can lose the log tail.

### 7.5 Harness upgrades (this is where confidence is won or lost) — ✅ **implemented (batch 4)**

**`gameTestServer` is a stub.** Verified:

```kotlin
tasks.register("gameTestServer") {
    if (isGameTestRun && tasks.names.contains("runServer")) dependsOn(tasks.named("runServer"))
}
```

- It is a `DefaultTask` — no `JavaExec`, no typed output. Everything real comes from `isGameTestRun`, computed at **configuration time** from `project.hasProperty("gameTest")` or `gradle.startParameter.taskNames`.
- Therefore `./gradlew check runServer` silently runs *without* the game tests, and `check` only compiles the `gameTest` source set (`gameTestSourceSet.classesTaskName`) — it never runs it.
- No timeout, no hung-JVM kill, no crash-report artifact. A hang burns the full 40 CI minutes and fails as a timeout with no diagnosis.

Recommended changes (≈4 h):

1. Typed `gameTestServer` (`dependsOn(runServer)`) with `timeout.set(Duration.ofMinutes(25))` and `outputs.upToDateWhen { false }`.
2. A `gameTestVerify` task that reads `run/server/logs/latest.log`, requires `SYNC_GAMETEST_OK`, forbids `SYNC_GAMETEST_FAILED`, prints the `N/M checks passed` line, and throws a `GradleException` with the last 40 log lines. Then the YAML becomes `./gradlew gameTestServer` with no `grep`, and developers get the same verdict locally.
3. Move the mode flag into one place (`-PgameTest` read from `providers.gradleProperty`), fix the stale workflow comment (ARCH-11), and archive `logs/` + `crash-reports/` via `finalizedBy`.

**JaCoCo floors: ratchet, and split the rule.**

- Move the numbers to `gradle.properties` (`sync.coverage.min.line`, `.branch`) so raising the floor is a one-line diff in the same PR that lands the tests. That is the only ratchet that survives a busy week; a checked-in JSON baseline comparator is 200 lines of Gradle to avoid editing two numbers.
- Add **per-package** rules for the risky packages (e.g. `common.tileentity` line ≥ 0.75, `common.block` branch ≥ 0.45) with the global rule as a backstop — otherwise the treadmill suite's strength hides the storage suite's weakness in the same package.
- Narrow the `client/**` exclusion to `client/model/**`, `client/render/**`, `client/entity/**`, and **include `HUDHandlerSync` now** (2 h of tests for 112 lines). Either document `TickHandlerClient` as a known 0 % with a plan, or add the `mc()` seam below and test `worldTick`.

**Keep the Java 8 test toolchain.** Mockito 4.11 + `mockito-inline` already mocks finals and statics — everything this codebase needs. Moving to Java 11/17 buys JUnit 5, AssertJ and Mockito 5, none of which unlock coverage here, and costs 4–6 h plus a second way to run the suite. PIT is the exception: modern PIT needs Java 11, so use **PIT 1.7.4** (the last Java 8 line).

**Mutation testing, once, by hand.** Point PIT at `mainSourceSet.output`, `targetClasses = ["com.mrfuzzihead.sync.common.*"]`, exclude client. Run it on four classes only — `TileEntityDualVertical`, `TileEntityShellStorage`, `BlockDualVertical`, `EventHandler` — and convert survivors into next week's tests. Expect it to expose exactly the `60/40/30/25/0/−10` boundary conditions and the `canSavePlayer < 0 → 60` one-shot. Do not put it in CI at this size.

**Property/fuzz testing:** only for the packet codecs, and only the hand-rolled fixed-seed loop in §7.3E. jqwik would drag in JUnit 5 for the same coverage.

**Static state and test order dependence.** Tests currently save/restore statics by hand, and two suites set `Sync.config = null` on teardown instead of restoring. The concrete inventory:

| Static | Currently reset by |
|---|---|
| `Sync.config`, `logger`, `channels`, `proxy` | ad-hoc per suite; two suites null them |
| `Sync.blockDualVertical`, `itemBlockPlacer`, `itemPlaceholder`, `creativeTabSync` | three suites |
| `Sync.hasMorphMod`, `hasCoFHCore` | one test (treadmill), not at all in the block suite |
| `Sync.treadmillEntityHashMap` | every TE/block suite |
| `Sync.instance` | never |
| `ShellHandler.playerShells`, `syncInProgress` | most suites |
| `ChunkLoadHandler.shellTickets` | one suite |
| `TileEntity.nameToClassMap` | per-suite `try`/`catch`, global and permanent |
| `MinecraftForge.EVENT_BUS` | `PacketSyncRequestTest` swaps and restores via reflection; nothing else knows |
| `DamageSource.outOfWorld.damageType` | **never** — a throwing test leaves it as `"shellConstruct"` |
| `BlockDualVertical.renderPass` | never |
| `Loader.instance` | permanently seeded by `ChunkLoadHandlerTest` |

**Fix:** one `SyncStateRule extends ExternalResource` that snapshots and restores all of it, plus `withServer(...)` / `eventBus(...)` helpers wrapping the `mockStatic` blocks. Migrate suites opportunistically; new suites use it from day one. This is the prerequisite for `@RunWith(Parameterized)` cross-product tests and for parallel classes later.

### 7.6 What can be tested headless and currently is not

- **Language files** (5 files: `en_US`, `de_DE`, `es_ES`, `ko_KR`, `ru_RU`, all at key parity). Assert: `en_US` contains every key referenced from Java; every non-English file has the same key set and the same `%s` count as `en_US`. ~60 lines, 1 hour, and it catches the class of bug that only appears when a German player runs `/sync clear`.
- **`mcmod.info` vs the `@Mod` annotation**: parse with Gson (already available), assert modid, version and dependency information agree. Catches "the mod declares 4.0.1 but the jar says 4.0.1-SNAPSHOT and clients refuse to join".
- **Golden NBT corpus**: ✅ done (batch 13) — compressed dumps for storage, constructor, treadmill and `ShellRegistryData` under `src/test/resources/golden/`; `GoldenNbtTest` loads each, re-serializes it, and pins absent/unknown-key behavior.
- **Absent/unknown keys**: ✅ done (batch 13) in `GoldenNbtTest` (defaults for an empty tag, unknown keys ignored).

### 7.7 What I would not test, and why

- `client/model/**` and `client/render/**` (2,131 LOC) — vertex geometry and GL state; a screenshot diff is a different project.
- `Sync.preLoad` config-property declaration plumbing (~45 lines) — iChunUtil code; the *values* are covered.
- `EventHandler.onKeyEvent` / `onRenderPlayer` (~90 lines) — need a live client; their duplicated math is covered via REF-8.
- `isLocalPlayer` / `getDistance` / hidden-when-occupied bounds — immediate visual feedback in-game.
- `spawnParticles` — particle counts, zero risk.
- Translations themselves — key parity and format safety, yes; prose quality, no.
- Already-strong surfaces (`shell`, `item`, `api`, `CommandSync`, `ChunkLoadHandler`, `TeleporterShell`) — adding tests there is churn.

---

## 8. Sequenced roadmap

Baseline **59.9–60.0 % line / 44.0 % branch**. Targets are conservative.

### Phase 0 — this branch, before any refactor (½ day)

1. Write tests that pin the current behavior of everything a refactor would touch: `resyncPlayer` boundaries, `getFacingYaw`, packet byte order, metadata mapping. (A refactor without these is how the `sync.*` package strings in ARCH-1 happened.)
2. Add `SyncStateRule` and use it in the new tests.
3. Commit the two bug-pinning tests that fail today (BUG-5, BUG-6) and fix the four-line bugs so the branch starts green.

### Phase 1 — the two state machines and the trust boundary (~18 h)

Files: `TileEntityDualVerticalResyncTest` (new, 9 tests), `TileEntityShellStorageTest` (+6), `BlockDualVerticalTest` (+8), `PacketCodecPropertyTest` (new, +fix BUG-9), `SyncTest` (new, 8), `SyncStateRule` (new).
Retires: death → respawn, cross-dimension transfer, `keepInventory`/`DamageSource` leaks, shell registration and occupancy, the only real client→server trust boundary, IMC parsing.
**Target 68 % line / 52 % branch**; raise the floor to `0.65 / 0.48` in the same PR.

### Phase 2 — block death paths, packets, small logic (~16 h)

Files: `BlockDualVerticalTest` (+5), `PacketUpdatePlayerOnZoomFinishTest` (+1), `PacketFuzzTest` (new), `PacketSyncRequestTest` (+3 hostile), `EventHandlerTest` (+4 client handlers), `TileEntityTreadmillTest` (+3), `TileEntityDualVerticalTest` (+2 preview helpers), `LangFileTest`/`MetadataTest` (new).
**Target 74 % line / 58 % branch**; raise the floor to `0.72 / 0.55`.

### Phase 3 — in-game integration and the harness (~26 h)

Typed `gameTestServer` + `gameTestVerify` + timeout + artifacts; per-package JaCoCo rules; `HUDHandlerSync` back in scope; `ScriptedServer` step queue; five scenarios (treadmill+pig, death→resync, hardcore, break-during-construction, save→restart→load); `TickHandlerClient` `mc()` seam + zoom/lock tests.
**Target 78 % line / 63 % branch**; raise the floor to `0.76 / 0.60`.

### Phase 4 — depth (~14 h)

PIT 1.7.4 on four classes ✅ (batch 17: 136/142 killed, 6 equivalent; `./gradlew pitestAll`, see `docs/MUTATION-TESTING.md`); golden NBT corpus and forward/backward-compat tests ✅ (batch 13); cross-dimension inventory bit-equality ✅ (batch 18, `CrossDimensionInventoryBitEqualityTest`); only then consider a `testModern` source set (verdict: no).

### Suggested order for the code fixes, independent of the test phases

1. **SEC-1, SEC-2** (S each) — stop the two exploitable packets.
2. **ARCH-1, ARCH-2** (S) — restore the Waila/AE2 integrations and the documented modder API; these are one-line string fixes with large payoffs.
3. **BUG-1, BUG-9, PERF-1, BUG-2** (S each) — data loss and client corruption.
4. **BUG-3** (M) + **SEC-3/SEC-4** (S each) — one dispatcher that enforces side, thread and validation.
5. **PERF-2, PERF-3** (S each) — algorithmic.
6. **REF-1..REF-6, REF-14..REF-19** (one batch commit) — zero-risk cleanup.
7. **BUG-4, BUG-5, BUG-6** (S) with tests first.
8. **ARCH-6** (L) — the persistent registry, which unlocks FEAT-1/FEAT-2.

---

## Appendix A — methodology and verification log

| Area | Runs | Verification |
|---|---|---|
| Correctness | 1 interrupted agent + hand review of `Sync`, `TileEntityDualVertical`, `TileEntityShellConstructor`, `TileEntityTreadmill`, `ShellHandler`, `EventHandler`, `BlockDualVertical`, `CommonProxy`, all 10 packets | Every §1 item was read in place; no unimplemented claim survived |
| Performance | 1 agent (36 tool calls) | Spot-checked the top-5 claims (`PacketShellState` duplication, `containsValue`, treadmill AABB, `powerAmount`, double `remove`) |
| Refactor/dead code | 1 agent (48 tool calls) | Dead-code claims include the grep and hit count; REF-1..REF-6 independently re-run |
| Architecture/compat | 1 agent (34 tool calls) | IMC strings, `@Mod`/`@Instance` casing, packet registration, iChunUtil bytecode, gameTest task definition all re-verified |
| Test strategy | 1 agent (48 tool calls) | Coverage numbers re-computed from `build/reports/jacoco/test/jacocoTestReport.xml`; existing-test claims sampled |

**Baseline reproduction**

```bash
./gradlew test jacocoTestReport        # BUILD SUCCESSFUL, 60.0 % line / 44.0 % branch
./gradlew jacocoTestCoverageVerification
./gradlew check                        # tests + coverage floor + gameTest compile
./gradlew gameTestServer               # requires run/server/eula.txt
```

**Known limitation of this audit:** no profiler run and no live server run were performed. §3 magnitudes are cost models, not measurements; §2's exploitability is established from the code path and the iChunUtil bytecode, but the exact in-game effect of each packet was not executed. Both are cheap to confirm in Phase 3 (the step-queue harness) and should be before anyone claims "fixed".

## Appendix B — file inventory with audit notes

| File | LOC | Notes |
|---|---|---|
| `Sync.java` (moved from `common/` in batch 19) | 320 | ARCH-2/ARCH-1 strings; config declaration plumbing; `@Mod` identity now from `common/Constants` |
| `common/tileentity/TileEntityDualVertical.java` | 497 | Highest-risk file: BUG-1, BUG-5, PERF-5, PERF-6, REF-9; no resync tests |
| `common/block/BlockDualVertical.java` | 675 | REF-10, REF-16, BUG-6, BUG-13/14, PERF-free but God-class |
| `common/tileentity/TileEntityTreadmill.java` | 461 | BUG-7, BUG-12, PERF-4, PERF-18 |
| `common/core/EventHandler.java` | 487 | radial duplication (REF-8), BUG-4, ARCH-9 |
| `client/core/TickHandlerClient.java` | 723 | BUG-2, PERF-7/11/12; excluded from coverage |
| `common/tileentity/TileEntityShellStorage.java` | 236 | 0 % on `updateEntity` (TEST §7.3B), PERF-9 |
| `common/tileentity/TileEntityShellConstructor.java` | 211 | REF-5/6, PERF-10 |
| `common/core/ChunkLoadHandler.java` | 139 | BUG-8, PERF-3, reflection |
| `common/shell/ShellHandler.java` | 96 | PERF-2, PERF-8; otherwise strong |
| `common/packet/PacketShellState.java` | 113 | PERF-1, BUG-9 |
| `common/packet/PacketUpdatePlayerOnZoomFinish.java` | 56 | SEC-1 |
| `common/packet/PacketSession.java` | 31 | SEC-2 |
| `common/packet/PacketSyncRequest.java` | 151 | SEC-3; best-tested handler |
| `client/model/ModelShellConstructor.java` | 604 | REF-7, PERF-15 |
| `client/model/ModelPixel.java` | 302 | REF-12, PERF-13, REF-3 |
| `client/render/RenderShellDestruction.java` | 138 | PERF-14/17 |
| `common/core/CommonProxy.java` | 70 | ARCH-7 (discriminator order), registry names |
