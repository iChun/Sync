# Sync

[![](https://img.shields.io/badge/Minecraft-1.7.10-62a34a)](https://minecraft.wiki/w/Java_Edition_1.7.10)
[![](https://img.shields.io/badge/Forge-10.13.4.1614-1e2b4f)](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.7.10.html)
[![](https://img.shields.io/badge/iChunUtil-4.2.3-e67e22)](https://www.curseforge.com/minecraft/mc-mods/ichunutil/files/2338149)
[![](https://img.shields.io/badge/Java-8-f89820)](https://adoptium.net/)
[![](https://img.shields.io/badge/License-LGPL--3.0-blue)](COPYING.LESSER)

Sync is a Minecraft 1.7.10 mod that lets you clone your player into artificial bodies ("shells") and move your mind
between them. Every shell is its own player instance with its own inventory, experience level and gamemode. Build one
in a Shell Constructor powered by pigs and wolves on a Treadmill, then walk into a Shell Storage unit to open the
radial menu and sync into it.

This is **MrFuzzihead's maintained fork** of iChun's original Sync mod. It keeps the original gameplay and adds bug
fixes, extra server configuration, a save-file shell registry, administrator repair commands, locale cleanup and a
full automated test harness (unit, in-game and mutation testing).

## What it adds

| Kind | Content |
|---|---|
| Blocks | Shell Constructor (builds a shell from a sample and Piggawatts), Shell Storage (holds a finished shell and opens the radial menu), Treadmill (generates Piggawatts from mobs); placed through the two-block Shell/Treadmill Placer |
| Items | Sync Core (crafting component), Shell/Treadmill Placer (deploys the dual blocks) |
| Gameplay | Radial shell selection, cross-dimensional syncing, home shells, death resync ("extra life"), hardcore world support, shell naming |
| Server tooling | Persistent shell registry that survives restarts and unloaded chunks, `/sync` operator commands, session-synced gameplay config |
| Integration | Treadmill registration via IMC or `SyncAPI`, `SyncStartEvent` cancellation hook, optional Morph / CoFH Core / WAILA support |

## Requirements

| Dependency | Version | Notes |
|---|---|---|
| Minecraft | 1.7.10 | |
| Minecraft Forge | 10.13.4.1614 | |
| [iChunUtil](https://www.curseforge.com/minecraft/mc-mods/ichunutil/files/2338149) | 4.2.3 (`required-after:iChunUtil@[4.0.0,)`) | Required at runtime for the config GUI and networking. No Sync API type references iChunUtil, so addon mods do not need it on their compile classpath. |
| Java | 8 | The mod targets Java 8 bytecode. |
| [Morph](https://www.curseforge.com/minecraft/mc-mods/morph) | optional | Allows morphed players to interact with shells and keeps morph rendering intact. |
| [CoFH Core](https://www.curseforge.com/minecraft/mc-mods/cofh-core) | optional | Enables the Redstone Flux energy bridge (`receiveEnergy`/`canConnectEnergy` on Sync tile entities). |
| [WAILA](https://www.curseforge.com/minecraft/mc-mods/waila) | optional | Adds the WAILA tooltip provider. |

The mod id is `sync` (lowercase) and the mod name is `Sync`. Both live in
`com.mrfuzzihead.sync.common.Constants`.

## Installation

1. Install Minecraft Forge 10.13.4.1614 for Minecraft 1.7.10.
2. Put `iChunUtil-4.2.3` and the Sync jar in the `mods/` folder.
3. Optionally add Morph, CoFH Core and/or WAILA.
4. Launch the game. Clients and servers must run the **same** Sync version: FML's default remote-version handshake
   rejects mismatched versions at join time.

## Getting started

1. Craft a **Sync Core**, then a **Shell Constructor**, a **Shell Storage** unit and a **Treadmill**.
2. Place the Shell Constructor and right-click it to provide a sample. This hurts (by default 2 half-hearts); the
   constructor stores who owns the shell and starts building it.
3. Place a Treadmill next to the constructor and bring a Pig or a Wolf to its center (a lead helps; you get it back).
   The treadmill generates Piggawatts that the constructor converts into construction progress.
4. When construction finishes, place a Shell Storage unit and supply it with redstone power. Its indicator turns
   green.
5. Walk into the powered storage unit. A radial menu opens showing the available shells; move the mouse toward the
   shell you want and left-click to confirm, or right-click to close the menu without syncing.
6. You are synced into the new shell. Your old body stays behind as an occupied shell.

### Shell naming and home shells

- Right-click a Shell Storage unit with a **bed** to mark it as a **home shell**. Home shells are shown with a
  `[Home]` marker in the radial list and are preferred for death resync when `prioritizeHomeShellOnDeath` is enabled.
- Right-click a Shell Storage unit with a **name tag** to name the shell.
- Entering a storage unit when you have no shells at all shows a chat message instead of opening an empty radial menu.

### Extra life and hardcore worlds

By default shells give you an "extra life": when the shell you are using dies, you are resynced to the nearest
available shell (or the nearest home shell, depending on configuration). This also works in Hardcore mode: if an
active backup shell exists, you are moved into it instead of losing the world. Health can be reduced on death sync
with `reduceHealthOnDeathSync` (2 = one heart).

Shells in unloaded chunks are remembered in the per-world registry, so an offline shell can still be chosen as a
respawn target (its chunk is loaded on demand) or inspected and repaired with `/sync`.

### Cross-dimensional syncing

Syncing across dimensions works by default, including the Nether. You cannot enter or leave shells in the End unless
`allowCrossDimensional` is set to `2` (the End rule is a separate check from ordinary cross-dimensional travel).

If a destination chunk is not currently loaded, the server asks for confirmation before syncing; confirm by
requesting the same shell again within 5 seconds. A missing destination world or shell shows a chat warning instead of
failing silently.

### Chunk loading

With `allowChunkLoading` enabled (default), named shells request a Forge chunk-loading ticket when they register.
This is experimental; set it to `false` if you do not want shells to keep chunks loaded while you are away.

## Crafting recipes

**Sync Core** (replace the Ender Pearl with a Beacon when hardcore recipes are active):

```text
[Daylight Sensor] [ Lapis Block  ] [Daylight Sensor]
[ Nether Quartz  ] [Ender Pearl* ] [ Nether Quartz ]
[    Emerald     ] [ Redstone Blk ] [    Emerald    ]
```

**Shell Constructor**:

```text
[ Obsidian ] [ Sync Core ] [ Obsidian ]
[Glass Pane] [Glass Pane] [Glass Pane]
[ Obsidian ] [ Redstone  ] [ Obsidian ]
```

**Shell Storage**:

```text
[ Obsidian ] [    Sync Core     ] [ Obsidian ]
[Glass Pane] [   Iron Block     ] [Glass Pane]
[ Obsidian ] [Iron Pressure Plate] [ Obsidian ]
```

**Treadmill**:

```text
[             ] [             ] [Daylight Sensor]
[Black Carpet ] [Black Carpet ] [   Iron Bar    ]
[  Obsidian   ] [  Obsidian   ] [   Redstone    ]
```

`hardcoreMode` controls the Sync Core recipe: `0` = never use the beacon recipe, `1` = always, `2` = only when the
world is in Hardcore mode (default).

## Configuration

Options are edited through iChunUtil's config GUI (the mod options screen). There are two categories: `gameplay` and
`clientOnly`. Gameplay options are read through the synced session config: the server sends the authoritative values
to clients when they log in, so clients never act on stale local copies.

### Gameplay

| Option | Default | Description |
|---|---|---|
| `shellConstructionPowerRequirement` | `48000` | Piggawatts required to finish constructing a shell. |
| `shellStoragePowerRequirement` | `0` | Piggawatts per tick required for a shell storage to stay active; `0` disables the requirement. |
| `allowCrossDimensional` | `1` | Cross-dimensional syncing: `0` = off, `1` = on, but not into/out of the End, `2` = including the End. |
| `reduceHealthOnDeathSync` | `0` | Additive health reduction applied on death sync (`2` = one heart). |
| `damageGivenOnShellConstruction` | `2` | Damage in half-hearts given when a shell sample is taken. |
| `overrideDeathIfThereAreAvailableShells` | `1` | Override death when shells exist: `0` = off, `1` = storage units only, `2` = storage units and constructors. |
| `prioritizeHomeShellOnDeath` | `true` | Prefer home shells when resyncing after death. |
| `crossDimensionalSyncingOnDeath` | `true` | Allow death-resync to choose shells in other dimensions. |
| `allowChunkLoading` | `true` | Request chunk-loading tickets for registered shells (experimental). |
| `dimensionBlacklist` | empty | Comma-separated numeric dimension ids where syncing to or from is forbidden, e.g. `-1,1`. |
| `treadmillBlacklist` | empty | Comma-separated fully-qualified entity class names banned from treadmills. Subclasses of listed classes are also excluded. |
| `keepInventoryOnSync` | `false` | Carry the inventory you are holding at sync time into the target instead of restoring the shell's stored inventory. |
| `hardcoreMode` | `2` | Hardcore recipe mode: `0` = never, `1` = always, `2` = only in Hardcore worlds. |
| `ratioRF` | `2` | Piggawatts produced per unit of Redstone Flux (default: 1 RF -> 2 PG). |

### Client only

| Option | Default | Description |
|---|---|---|
| `showAllShellInfoInGui` | `1` | Shell detail in the radial menu: `0` = hide shell info, `1` = name only, `2` = full detail (name, coordinates and dimension). |

Dimension blacklists use numeric dimension ids (for example `0,-1,1`). Treadmill blacklists use fully-qualified class
names (for example `net.minecraft.entity.passive.EntityPig`). Both lists accept empty entries and ignore stray
whitespace and non-numeric tokens in the dimension list.

## Commands

Operator tooling is restricted to permission level 4 (op) and works from the shell registry even when a player is
offline.

| Command | Effect |
|---|---|
| `/sync list <player>` | Lists the player's live shells (position, dimension, type, home flag, progress and state) and any persisted shells whose chunk is not loaded (marked `(unloaded)`). |
| `/sync clear <player>` | Clears an in-progress sync/death-sync state for an online player. Use when a player is stuck "in limbo". |
| `/sync reset <player>` | Resets all of the player's live shells (aborting syncs, releasing chunk tickets) and removes their persisted registry records, including offline or unloaded shells. |

Usage: `/sync <clear|list|reset> <player>`.

## For modders

### Treadmill registration

The simplest way to let your entity power a treadmill is an IMC message sent to the `sync` target (lowercase; IMC
targets are case-sensitive, so `"Sync"` is not delivered):

```java
FMLInterModComms.sendMessage("sync", "treadmill", "net.minecraft.entity.passive.EntityWolf:4");
```

`classPath:power` must include the package, and `power` must be an integer. Wolf (`4`) and Pig (`2`) are registered by
default.

Mods that compile against Sync should use the typed API instead:

```java
import com.mrfuzzihead.sync.api.SyncAPI;

SyncAPI.registerTreadmillEntity(EntityWolf.class, 4);
```

`SyncAPI.registerTreadmillEntity` is superclass-aware: registering a base class (for example `EntityTameable`) covers
its subclasses. `SyncAPI.powerFor(Class)`, `SyncAPI.isRegistered(Class)` and `SyncAPI.registry()` let you query the
effective mapping. Registrations still pass through the server's `treadmillBlacklist`.

### Sync start event

`com.mrfuzzihead.sync.api.SyncStartEvent` is a cancellable Forge event posted on the server thread before any sync
state is mutated. Listeners can reject a transfer before the origin shell is occupied and before any packets are sent.
The event exposes defensive copies of the previous and next player tags (`prevPlayerTag`, `nextPlayerTag`), the target
coordinates (`x`, `y`, `z`), `getShell()` (the target shell, or null) and `getTargetDimension()`. Canceling the event
aborts the transfer.

The API package is documented in `src/main/java/com/mrfuzzihead/sync/api/package-info.java`.

## Languages

Packaged translations: `en_US`, `de_DE`, `es_ES`, `ko_KR` and `ru_RU`. Every packaged locale has the same key set as
`en_US` (enforced by `LangFileTest`); missing locales fall back to `en_US`.

## Building

The build is driven by the GTNH Gradle convention plugin (Gradle 9.7.1, JDK 25 daemon as pinned in `.java-version`).
The mod targets Java 8 and the unit tests run on a Java 8 toolchain.

```sh
./gradlew build              # compile, tests, formatting, coverage gate and gameTest compilation
./gradlew test               # unit tests only
./gradlew jacocoTestReport   # HTML coverage report -> build/reports/jacoco/test/html
./gradlew runClient          # dev client
./gradlew runServer          # dev dedicated server
```

### Testing

The project uses three layers of automated checks:

| Command | What it runs |
|---|---|
| `./gradlew test` | Headless JUnit 4 + Mockito suite (currently 919 tests) |
| `./gradlew check` | The unit suite plus Spotless, Checkstyle, the JaCoCo coverage gate and gameTest compilation |
| `./gradlew gameTestServer` | Boots a real dedicated server, runs the in-game assertions in `src/gameTest/java` (94 checks), writes `SYNC_GAMETEST_OK` or `SYNC_GAMETEST_FAILED` and exits. Requires `run/server/eula.txt` (`eula=true`) |
| `./gradlew pitestAll` | PIT 1.7.4 mutation testing on `ShellRegistryData`, `PacketBuf`, `ShellState` and `CommandSync` (hand-run, not part of `check`) |

Current coverage is about **99.8 % line / 99 % branch** (branch coverage can vary by a couple of tenths between runs
because of hash-map iteration order), with per-package floors enforced in `addon.gradle.kts` (global floor 0.99 / 0.98). The in-game test source set is deliberately excluded from the published jar and is not instrumented
for coverage: in a Forge 1.7.10 dev launch the runtime class bytes differ from the compiled classes, so an in-game
exec file cannot be merged with the unit-test report.

The unit tests use a Java 8 toolchain and have LWJGL 2.9.4 on the test runtime so client classes (`Minecraft`) can be
statically mocked headlessly. Real vanilla `Blocks`/`Items` constants are null in that headless JVM; tests use mocked
blocks and raw NBT where needed.

See [docs/CODEBASE-AUDIT.md](docs/CODEBASE-AUDIT.md) for the full audit record (findings, per-batch log, coverage
tables and the deliberately deferred client-render items PERF-11/12/14), and
[docs/MUTATION-TESTING.md](docs/MUTATION-TESTING.md) for the PIT setup, baseline results and documented equivalent
survivors.

## Contributing

Bug reports and pull requests are welcome. Read [docs/CODEBASE-AUDIT.md](docs/CODEBASE-AUDIT.md) before structural
changes: it records the known limitations, the test harnesses and the deferred work. Please keep the unit suite,
in-game checks and coverage floors green.

CI runs the unit suite and in-game checks through the workflows in `.github/workflows/` on every push and pull request;
tagged pushes build a release through the GTNH release workflow.

## License

Sync is licensed under the **GNU Lesser General Public License v3.0 (LGPL-3.0)**.

- [COPYING.LESSER](COPYING.LESSER) contains the GNU Lesser General Public License v3.0 additional permissions.
- [COPYING](COPYING) contains the GNU General Public License v3.0 terms that the LGPLv3 incorporates.

Both license texts are shipped inside every jar (binary and sources) under `META-INF/`. The repository and the published
Maven artifacts include the sources so recipients can rebuild and modify the library as required by the LGPLv3. Any
redistributed modified version must remain under the LGPLv3 and keep the license notices intact.

The original Sync mod is Copyright (C) iChun; this fork's changes are maintained by MrFuzzihead under the same
license. Optional dependencies (iChunUtil, Morph, CoFH Core, WAILA) are separate works under their own licenses and are
not bundled with Sync.

## Credit

Sync was originally created by **iChun** for ModJam 3. This fork is maintained by **MrFuzzihead** for Minecraft 1.7.10
and the GTNH ecosystem. The original concept was loosely inspired by CorridorDigital's *Sync* web series; the idea for
the mod came from GTA V's character switching.
