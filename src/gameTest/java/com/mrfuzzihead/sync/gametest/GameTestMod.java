package com.mrfuzzihead.sync.gametest;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;

/**
 * Test-only mod: a separate, non-shipped {@code @Mod} that asserts Sync works against the real game.
 *
 * <p>
 * It lives in the {@code gameTest} source set and is only put on the classpath by {@code ./gradlew gameTestServer}
 * (or {@code -PgameTest}), so it never reaches the published jar. Run it with:
 * </p>
 *
 * <pre>
 * mkdir -p run/server &amp;&amp; echo "eula=true" &gt; run/server/eula.txt
 * ./gradlew gameTestServer
 * </pre>
 *
 * <p>
 * The assertions run on the server thread at {@link FMLServerStartedEvent}: the overworld exists there, every mod
 * has finished initialization (including Sync's own {@code serverStarted}, which populates the session config), and
 * block mutations are legal without a tick-loop hand-off. No assertion needs a tick, so there is no tick handler.
 * </p>
 */
@Mod(
    modid = GameTestMod.MOD_ID,
    name = "Sync Game Tests",
    version = "1.0",
    acceptableRemoteVersions = "*",
    dependencies = "required-after:sync")
public class GameTestMod {

    public static final String MOD_ID = "syncgametest";
    static final String OK_MARKER = "SYNC_GAMETEST_OK";
    static final String FAIL_MARKER = "SYNC_GAMETEST_FAILED";

    /** Guards against a second server start in the same JVM (for example a client that joins a world). */
    private boolean ran;

    @Mod.EventHandler
    public void onServerStarted(FMLServerStartedEvent event) {
        if (ran) return;
        ran = true;

        int failures;
        int checks;
        try {
            failures = ServerGameTests.runAll();
            checks = ServerGameTests.checkCount();
        } catch (Throwable t) {
            t.printStackTrace();
            System.out.println(FAIL_MARKER + ": " + t);
            exit(1);
            return;
        }

        System.out.println("[SYNC-GAMETEST] " + (checks - failures) + "/" + checks + " checks passed");
        if (failures > 0) {
            System.out.println(FAIL_MARKER + ": " + failures + " assertion(s) failed, see above");
            exit(1);
        } else {
            System.out.println(OK_MARKER);
            exit(0);
        }
    }

    /**
     * Exits through FML rather than {@link System#exit(int)}: the graceful path stops the server and flushes the
     * JaCoCo agent, which the CI log and the coverage report both depend on.
     */
    private static void exit(int status) {
        FMLCommonHandler.instance()
            .exitJava(status, false);
    }
}
