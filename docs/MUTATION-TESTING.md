# Mutation Testing (PIT)

Phase 4 adds a hand-run PIT mutation-testing task for four core classes. It is deliberately **not** wired into
`check`: the suite runs on a Java 8 toolchain and PIT is a diagnostic tool used when tests are changed, not a CI gate.

## How to run

```bash
# One class (property selects the target)
./gradlew pitest -PpitestClass=ShellRegistryData
./gradlew pitest -PpitestClass=PacketBuf
./gradlew pitest -PpitestClass=ShellState
./gradlew pitest -PpitestClass=CommandSync

# All four classes (one focused PIT invocation per class)
./gradlew pitestAll
```

Reports are written to `build/reports/pitest/<class>/` as HTML and XML (`mutations.xml`).

## Setup

- PIT **1.7.4** command-line artifact (`org.pitest:pitest-command-line:1.7.4`, from `mavenCentral()`) in the
  dedicated `pitestCli` configuration. This is the last PIT line that runs on Java 8 and supports JUnit 4 natively,
  so the production/test toolchain is unchanged.
- The `JavaExec` tasks run on the project's Java 8 toolchain launcher (same launcher as `test`) with the
  `test` runtime classpath (main + test outputs, resources, compileOnly dependencies, LWJGL).
- Per-class focused runs only execute the matching test class, not the full 850-test suite.

| Target class | `targetClasses` | `targetTests` |
| --- | --- | --- |
| `ShellRegistryData` | `com.mrfuzzihead.sync.common.shell.ShellRegistryData*` | `ShellRegistryDataTest` |
| `PacketBuf` (+ `Pos`) | `com.mrfuzzihead.sync.common.packet.PacketBuf*` | `PacketBufTest` |
| `ShellState` | `com.mrfuzzihead.sync.common.shell.ShellState` | `ShellStateTest` |
| `CommandSync` | `com.mrfuzzihead.sync.common.core.CommandSync` | `CommandSyncTest` |

Options: `--mutators DEFAULTS`, `--timeoutConst 6000`, `--threads 4`, `--outputFormats XML,HTML`,
`--timestampedReports=false`, fixed `--reportDir build/reports/pitest/<class>`.

## Results

Baseline was the suite before the Phase 4 survivor tests; final is after adding them. PIT elapsed time is the
analysis total reported by the task (excludes Gradle configuration/compile overhead).

| Class | Mutants | Baseline killed | Baseline survived | Final killed | Final survived | PIT time |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| `ShellRegistryData` | 73 | 64 | 9 | 68 | 5 | ~11 s |
| `PacketBuf` (+ `Pos`) | 2 | 2 | 0 | 2 | 0 | ~2 s |
| `ShellState` | 15 | 13 | 2 | 14 | 1 | ~8 s |
| `CommandSync` | 52 | 47 | 5 | 52 | 0 | ~12 s |
| **Total** | **142** | **126** | **16** | **136** | **6** | **~33 s** |

All 10 non-equivalent survivors were killed; the 6 remaining mutants are equivalent/unobservable under the class
contracts.

## Tests added to kill survivors

- `ShellRegistryDataTest`
  - `mutationsMarkTheRegistryDirty`: verifies `markDirty()` on new add, replace, and remove, and that a no-op add
    leaves the data clean (kills the removed `markDirty` calls in `add` and `remove`).
  - `aZeroVersionTagIsIgnoredEvenWhenShellsArePresent`: a version 0 tag containing a valid `shells` list still
    loads as empty (kills the removed version guard in `readFromNBT`).
- `ShellStateTest`
  - `tickIsNoOpAtTheRequirementEvenWithNegativePower`: at exactly the requirement, negative received power must not
    lower `buildProgress` (kills the `<` to `<=` boundary mutation).
- `CommandSyncTest`
  - `listOmitsTheNameSuffixForStoredShellsWithoutAName`: stored records with an empty name must not print
    `name=` (kills the `isEmpty()` conditional mutation in `describe(Record)`).
  - `resetReportsTheNumberOfRemovedStoredShells`: the success message reports the count of removed stored records
    (kills the `storedRemoved++` increment/conditional/math mutations).
  - `listDescribesGenericShellsAndMissingWorldProviders` (strengthened): now also asserts that a generic shell
    reports `type=<simple class name>` (kills the empty-string return in `typeOf`).

## Equivalent / unobservable survivors

| Class | Method / line | Mutator | Why it stays alive |
| --- | --- | --- | --- |
| `ShellRegistryData` | `forPlayer` 232 | `RemoveConditionalMutator_EQUAL_ELSE` | Null-guard replaced with `false`: falls through to the loop, where `String.equalsIgnoreCase(null)` is `false` for every record, so the result is still an empty list. |
| `ShellRegistryData` | `forPlayer` 233 | `EmptyObjectReturnValsMutator` | Null path returns `Collections.emptyList()` instead of a fresh `ArrayList`; both are empty snapshots and the method does not promise a mutable list. |
| `ShellRegistryData` | `readFromNBT` 154 | `ConditionalsBoundaryMutator` | Loop bound `<` -> `<=`: the extra out-of-range `getCompoundTagAt` returns an empty compound whose owner is `""`, which the owner check skips. |
| `ShellRegistryData` | `remove` 208 | `RemoveConditionalMutator_EQUAL_ELSE` | Null-name guard replaced with `false`: the loop falls through and `equalsIgnoreCase(null)` rejects every record, returning `false` as before. |
| `ShellRegistryData.Record` | `hashCode` 123 | `PrimitiveReturnsMutator` | `Objects.hash(...)` replaced with `0`; constant zero still satisfies the `equals`/`hashCode` contract (only collision performance changes), so it is not observable through the API. |
| `ShellState` | `tick` 34 | `ConditionalsBoundaryMutator` | Clamp `>` -> `>=`: when the sum equals the requirement, assigning the requirement is a no-op because the value already equals it. |
