// Extra build configuration for the GTNH/RFG build.
//
// The test harness (JaCoCo, the Java 8 unit-test launcher, and the in-game `gameTest` source set with its
// `gameTestServer` task) lives here. It mirrors the setup used in MrFuzzihead/PeripheralsPlusPlus and
// MrFuzzihead/OpenPeripheral.

import java.math.BigDecimal
import java.time.Duration

import org.gradle.api.GradleException
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.testing.jacoco.plugins.JacocoPluginExtension
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification
import org.gradle.testing.jacoco.tasks.JacocoReport

// ---------------------------------------------------------------------------------------------------------
// Unit tests + coverage
// ---------------------------------------------------------------------------------------------------------

apply(plugin = "jacoco")

project.extensions.configure(JacocoPluginExtension::class.java) {
    toolVersion = "0.8.16"
}

tasks.withType<Test>().configureEach {
    extensions.configure(JacocoTaskExtension::class.java) {
        isEnabled = true
    }
    // The mod targets Java 8 bytecode; run the suite on the same JVM generation the mod supports. Mockito 4's
    // inline mock maker also behaves best there.
    javaLauncher.set(
        project.extensions.getByType(JavaToolchainService::class.java).launcherFor {
            languageVersion.set(JavaLanguageVersion.of(8))
        }
    )
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Tests need the compileOnly dependencies too: several production classes implement compileOnly supertypes
// (cofh.api.energy, Morph, Waila), so a test cannot even name the class without them on its classpath.
val mainSourceSet = project.extensions.getByType(SourceSetContainer::class.java).getByName("main")
configurations.named("testCompileClasspath") {
    extendsFrom(configurations.named("compileOnly").get())
}
configurations.named("testRuntimeClasspath") {
    extendsFrom(configurations.named("compileOnly").get())
}

// Only the unit test run feeds the report. The in-game (gameTestServer) run is deliberately not instrumented: in a
// Forge 1.7.10 *dev* launch the runtime class bytes differ from the compiled ones (verified: every JaCoCo class id
// differs), so a gameTest exec file cannot be merged with the on-disk classes. Reports would only show 0% coverage.
val jacocoExecFiles = project.files(project.layout.buildDirectory.file("jacoco/test.exec"))

// The floors live in gradle.properties so raising them is a one-line diff in the same PR that lands the tests.
// The literals here are the previous hard-coded values, kept as fallbacks.
val coverageMinLine = BigDecimal(
    providers.gradleProperty("sync.coverage.min.line").getOrElse("0.55")
)
val coverageMinBranch = BigDecimal(
    providers.gradleProperty("sync.coverage.min.branch").getOrElse("0.40")
)

fun jacocoClassDirs() = project.files(mainSourceSet.output.classesDirs).asFileTree.matching {
    // Generated version holder and the client rendering code are not meaningfully testable headless;
    // measuring them would only dilute the number. The exclusion is deliberately narrow: client classes that only
    // need a live game client (models, renderers, client entities and the two ticking/proxy entry points) are out,
    // while the headless-testable helpers in the same package are measured.
    exclude(
        "com/mrfuzzihead/sync/Tags.class",
        "com/mrfuzzihead/sync/client/model/**",
        "com/mrfuzzihead/sync/client/render/**",
        "com/mrfuzzihead/sync/client/entity/**",
        "com/mrfuzzihead/sync/client/core/TickHandlerClient.class",
        "com/mrfuzzihead/sync/client/core/ClientProxy.class",
        // Mixins are annotation-processed into the game class bytes; there is nothing executable to unit test.
        "com/mrfuzzihead/sync/mixins/**"
    )
}

tasks.named<JacocoReport>("jacocoTestReport") {
    group = "verification"
    description = "Generates HTML and XML JaCoCo coverage reports from the unit test run"
    dependsOn(tasks.named("test"))

    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }

    classDirectories.setFrom(jacocoClassDirs())
    sourceDirectories.setFrom(mainSourceSet.allJava.srcDirs)
    executionData.setFrom(jacocoExecFiles)
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    group = "verification"
    description = "Fails the build when unit test coverage drops below the configured floor"
    dependsOn(tasks.named("test"))

    classDirectories.setFrom(jacocoClassDirs())
    sourceDirectories.setFrom(mainSourceSet.allJava.srcDirs)
    executionData.setFrom(jacocoExecFiles)

    violationRules {
        // Global backstop. The suite measures ~99.7% line / ~98.7% branch; the floor sits below that so a small
        // refactor does not fail CI, but a real regression does.
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = coverageMinLine
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = coverageMinBranch
            }
        }

        // Per-package rules for the risky packages, all comfortably below the measured values. Without these the
        // strong suites hide the weak ones inside the same global average.
        //
        // The includes list carries both the dotted and the slashed package name on purpose: JaCoCo package nodes
        // are named one of the two depending on the element naming, and a pattern that matches nothing makes the
        // rule silently vacuous.
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.tileentity",
                "com/mrfuzzihead/sync/common/tileentity"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.packet",
                "com/mrfuzzihead/sync/common/packet"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.95")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.core",
                "com/mrfuzzihead/sync/common/core"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.block",
                "com/mrfuzzihead/sync/common/block"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.shell",
                "com/mrfuzzihead/sync/common/shell"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.client.integration",
                "com/mrfuzzihead/sync/client/integration"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.client.core",
                "com/mrfuzzihead/sync/client/core"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.94")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.common.item",
                "com/mrfuzzihead/sync/common/item"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.98")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync.api",
                "com/mrfuzzihead/sync/api"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
        // The mod entrypoint was the weakest class in the audit; the lifecycle/IMC tests are what moved it.
        rule {
            element = "PACKAGE"
            includes = listOf(
                "com.mrfuzzihead.sync",
                "com/mrfuzzihead/sync",
                "com.mrfuzzihead.sync.common",
                "com/mrfuzzihead/sync/common"
            )
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.95")
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = BigDecimal("0.97")
            }
        }
    }
}

// `check` runs the tests and enforces the floor, so CI catches coverage regressions.
tasks.named("check").configure {
    dependsOn(tasks.named("jacocoTestCoverageVerification"))
}

// ---------------------------------------------------------------------------------------------------------
// Mutation testing (PIT, hand-run; deliberately not wired into `check`)
// ---------------------------------------------------------------------------------------------------------
//
// PIT 1.7.4 is the last PIT line that runs on Java 8 and supports JUnit 4 natively, so it matches the unit-test
// toolchain above without touching the production build. The CLI artifact is run through a JavaExec task;
// the old Gradle plugin is incompatible with Gradle 9. Run a single target with
// `./gradlew pitest -PpitestClass=PacketBuf` or all four with `./gradlew pitestAll`.

val pitestCli = configurations.create("pitestCli") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies.add("pitestCli", "org.pitest:pitest-command-line:1.7.4")

// Target key -> (targetClasses, targetTests). Only the focused test classes run, not the whole 850-test suite.
val pitestTargets: Map<String, Pair<String, String>> = mapOf(
    "ShellRegistryData" to Pair(
        "com.mrfuzzihead.sync.common.shell.ShellRegistryData*",
        "com.mrfuzzihead.sync.shell.ShellRegistryDataTest"
    ),
    "PacketBuf" to Pair(
        "com.mrfuzzihead.sync.common.packet.PacketBuf*",
        "com.mrfuzzihead.sync.packet.PacketBufTest"
    ),
    "ShellState" to Pair(
        "com.mrfuzzihead.sync.common.shell.ShellState",
        "com.mrfuzzihead.sync.shell.ShellStateTest"
    ),
    "CommandSync" to Pair(
        "com.mrfuzzihead.sync.common.core.CommandSync",
        "com.mrfuzzihead.sync.core.CommandSyncTest"
    )
)

fun registerPitestTask(taskName: String, targetKey: String): TaskProvider<JavaExec> =
    tasks.register<JavaExec>(taskName) {
        group = "verification"
        description = "Runs PIT 1.7.4 mutation testing on $targetKey (hand-run; not part of check)"

        val (targetClasses, targetTests) = pitestTargets.getValue(targetKey)

        dependsOn(tasks.named("testClasses"))
        classpath = configurations.named("pitestCli").get() +
            project.extensions.getByType(SourceSetContainer::class.java).getByName("test").runtimeClasspath
        mainClass.set("org.pitest.mutationtest.commandline.MutationCoverageReport")
        javaLauncher.set(
            project.extensions.getByType(JavaToolchainService::class.java).launcherFor {
                languageVersion.set(JavaLanguageVersion.of(8))
            }
        )

        args(
            "--reportDir", project.layout.buildDirectory.dir("reports/pitest/$targetKey").get().asFile.absolutePath,
            "--targetClasses", targetClasses,
            "--targetTests", targetTests,
            "--sourceDirs", project.layout.projectDirectory.dir("src/main/java").asFile.absolutePath,
            "--mutators", "DEFAULTS",
            "--outputFormats", "XML,HTML",
            "--timestampedReports=false",
            "--threads", "4",
            "--timeoutConst", "6000"
        )
    }

val pitestPerTargetTasks = pitestTargets.keys.associateWith { key ->
    registerPitestTask("pitest$key", key)
}

// Default single-class entry point; select the class with -PpitestClass=<key>.
tasks.register<JavaExec>("pitest") {
    group = "verification"
    description = "Runs PIT 1.7.4 on one class (-PpitestClass=ShellRegistryData|PacketBuf|ShellState|CommandSync)"
    val selected = providers.gradleProperty("pitestClass").orElse("ShellRegistryData").get()
    val target = pitestTargets[selected]
        ?: throw GradleException("Unknown pitestClass '$selected'; expected one of ${pitestTargets.keys.joinToString()}")
    val (targetClasses, targetTests) = target
    val reportKey = selected

    dependsOn(tasks.named("testClasses"))
    classpath = configurations.named("pitestCli").get() +
        project.extensions.getByType(SourceSetContainer::class.java).getByName("test").runtimeClasspath
    mainClass.set("org.pitest.mutationtest.commandline.MutationCoverageReport")
    javaLauncher.set(
        project.extensions.getByType(JavaToolchainService::class.java).launcherFor {
            languageVersion.set(JavaLanguageVersion.of(8))
        }
    )
    args(
        "--reportDir", project.layout.buildDirectory.dir("reports/pitest/$reportKey").get().asFile.absolutePath,
        "--targetClasses", targetClasses,
        "--targetTests", targetTests,
        "--sourceDirs", project.layout.projectDirectory.dir("src/main/java").asFile.absolutePath,
        "--mutators", "DEFAULTS",
        "--outputFormats", "XML,HTML",
        "--timestampedReports=false",
        "--threads", "4",
        "--timeoutConst", "6000"
    )
}

tasks.register("pitestAll") {
    group = "verification"
    description = "Runs PIT 1.7.4 on all four Phase 4 target classes"
    dependsOn(pitestPerTargetTasks.values)
}

// ---------------------------------------------------------------------------------------------------------
// In-game test mod (never shipped)
// ---------------------------------------------------------------------------------------------------------

val gameTestSourceSet = project.extensions.getByType(SourceSetContainer::class.java).create("gameTest")

configurations.getByName(gameTestSourceSet.compileClasspathConfigurationName)
    .extendsFrom(configurations.getByName("compileClasspath"))
configurations.getByName(gameTestSourceSet.runtimeClasspathConfigurationName)
    .extendsFrom(configurations.getByName("runtimeClasspath"))
gameTestSourceSet.compileClasspath += mainSourceSet.output
gameTestSourceSet.compileClasspath += mainSourceSet.compileClasspath
gameTestSourceSet.runtimeClasspath += mainSourceSet.output
gameTestSourceSet.runtimeClasspath += mainSourceSet.runtimeClasspath
// The game-test mod is plain Java 8. Leaving Jabel's compiler plugin on this source set's classpath makes javac
// auto-load it through ServiceLoader, which then needs ByteBuddy's agent (not present here).
gameTestSourceSet.compileClasspath = gameTestSourceSet.compileClasspath
    .filter { !it.name.contains("jabel") }

val isGameTestRun = project.hasProperty("gameTest") ||
    gradle.startParameter.taskNames.any { it.contains("gameTestServer") }

if (isGameTestRun) {
    tasks.withType<JavaExec>().configureEach {
        if (name.startsWith("runServer") || name.startsWith("runClient")) {
            classpath += gameTestSourceSet.output
            // A reused dev world may reference blocks from mods that are no longer installed; the game test is not
            // about that, so answer FML's "continue anyway?" prompt up front instead of blocking on stdin.
            systemProperty("fml.queryResult", "confirm")
        }
    }
}

tasks.named("check").configure {
    dependsOn(gameTestSourceSet.classesTaskName)
}

// Copies whatever the run produced into build/ so CI can upload one directory. Missing directories are not an
// error: a run that dies before writing a log still needs its (empty) artifact path to exist for the upload step.
tasks.register<Copy>("copyGameTestLogs") {
    group = "verification"
    description = "Copies the game-test server logs and crash reports into build/gametest-artifacts"

    val logsDir = project.layout.projectDirectory.dir("run/server/logs")
    val crashDir = project.layout.projectDirectory.dir("run/server/crash-reports")

    from(logsDir) { into("logs") }
    from(crashDir) { into("crash-reports") }
    into(project.layout.buildDirectory.dir("gametest-artifacts"))

    // Never race the verification, which is still reading the live log files.
    mustRunAfter("gameTestVerify")

    onlyIf { logsDir.asFile.exists() || crashDir.asFile.exists() }
}

// Reads the server log and decides pass/fail, so developers get the same verdict locally as CI gets.
tasks.register("gameTestVerify") {
    group = "verification"
    description = "Verifies the dedicated-server run wrote SYNC_GAMETEST_OK and no failure marker"

    // Resolve the directory at configuration time so the task action captures only a serializable File. Everything
    // else lives inside the action: capturing build-script values would break the configuration cache.
    val logDir = layout.projectDirectory.dir("run/server/logs")
        .asFile

    if (tasks.names.contains("runServer")) {
        mustRunAfter("runServer")
    }

    doLast {
        val successMarker = "SYNC_GAMETEST_OK"
        val failureMarker = "SYNC_GAMETEST_FAILED"
        val summaryPattern = Regex("""\[SYNC-GAMETEST\] \d+/\d+ checks passed""")

        val latest = java.io.File(logDir, "latest.log")
        if (!latest.isFile) {
            throw GradleException(
                "Game test log not found: ${latest.absolutePath}. The dedicated server did not start or did not " +
                    "write a log; refusing to report success without evidence."
            )
        }

        // Scan only the logs the current run writes. FML rotates the previous run into fml-server-N.log on the next
        // start, so scanning every *.log would fail the build on a stale SYNC_GAMETEST_FAILED left by an earlier run.
        val logFiles = logDir.listFiles { file ->
            file.isFile && (file.name == "latest.log" || file.name.endsWith("-latest.log"))
        }
            ?.sortedBy { it.name }
            ?: emptyList()

        val contents = logFiles.associateWith { it.readText() }
        val failing = contents.filterValues { it.contains(failureMarker) }.keys
        val passing = contents.filterValues { it.contains(successMarker) }.keys

        contents.values.forEach { text ->
            text.lineSequence()
                .filter { summaryPattern.containsMatchIn(it) }
                .forEach { println(it.trim()) }
        }

        if (failing.isNotEmpty() || passing.isEmpty()) {
            val reason = if (failing.isNotEmpty()) {
                "found $failureMarker in ${failing.joinToString { "log " + it.name }}"
            } else {
                "no $successMarker marker in " +
                    (logFiles.joinToString { it.name }.ifEmpty { "any log (no *.log files)" })
            }
            val tail = latest.readLines().takeLast(40).joinToString("\n")
            throw GradleException(
                "Game test failed: $reason.\nLast 40 lines of ${latest.name}:\n$tail"
            )
        }
    }
}

tasks.register("gameTestServer") {
    group = "verification"
    description = "Boots a dedicated server, runs the in-game game test mod, and verifies its verdict"

    // A game run is never up to date, and a hung JVM must not burn the full CI budget.
    outputs.upToDateWhen { false }
    timeout.set(Duration.ofMinutes(25))

    if (isGameTestRun && tasks.names.contains("runServer")) dependsOn(tasks.named("runServer"))
    dependsOn(tasks.named("gameTestVerify"))

    // Archive logs and crash reports even when the run or the verification fails.
    finalizedBy(tasks.named("copyGameTestLogs"))
}

// LGPL-3.0 compliance: every jar (binary and sources) ships the LGPLv3 additional-permissions text and the GNU GPLv3
// terms it incorporates, matching COPYING / COPYING.LESSER at the repository root.
tasks.withType<Jar>().configureEach {
    from(project.rootProject.file("COPYING")) { into("META-INF") }
    from(project.rootProject.file("COPYING.LESSER")) { into("META-INF") }
}
