package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mrfuzzihead.sync.common.Constants;

/**
 * Pins the packaged {@code mcmod.info} against the {@code @Mod} annotation. The source file carries
 * <code>${modId}</code>-style tokens that the build replaces, so this is also the only check that
 * {@code processResources} actually ran and produced metadata that FML and the launcher can read.
 */
public class MetadataTest {

    private static final String MC_VERSION = "1.7.10";

    @Test
    public void modInfoHasExactlyOneModEntry() {
        assertEquals("mcmod.info must describe exactly one mod", 1, modList().size());
    }

    @Test
    public void modInfoDeclaresTheLowercaseSyncId() {
        String modId = stringField(modEntry(), "modid");

        assertEquals("sync", modId);
        assertEquals(Constants.MOD_ID, modId);
    }

    @Test
    public void modInfoDeclaresAConcreteVersion() {
        String version = stringField(modEntry(), "version");

        assertFalse(
            "mcmod.info version is empty",
            version.trim()
                .isEmpty());
        assertFalse("mcmod.info version still contains an unexpanded token: " + version, version.contains("${"));
        assertFalse("mcmod.info version is the string 'null'", "null".equals(version));
    }

    @Test
    public void modInfoDeclaresTheMinecraftVersion() {
        assertEquals(MC_VERSION, stringField(modEntry(), "mcversion"));
    }

    @Test
    public void modInfoDescribesTheMod() {
        JsonObject entry = modEntry();

        assertEquals("Sync", stringField(entry, "name"));
        assertTrue("mcmod.info has no 'authorList' field", entry.has("authorList"));
        JsonArray authors = entry.getAsJsonArray("authorList");
        assertTrue("mcmod.info authorList is empty", authors.size() > 0);
    }

    @Test
    public void mcmodInfoDeclaresTheRequiredMod() {
        JsonObject entry = modEntry();

        assertTrue("mcmod.info has no 'requiredMods' field", entry.has("requiredMods"));
        JsonArray requiredMods = entry.getAsJsonArray("requiredMods");
        boolean declaresIchunUtil = false;
        for (int i = 0; i < requiredMods.size(); i++) {
            if ("iChunUtil".equals(
                requiredMods.get(i)
                    .getAsString())) {
                declaresIchunUtil = true;
            }
        }
        assertTrue("mcmod.info requiredMods must name iChunUtil", declaresIchunUtil);
    }

    @Test
    public void mcmodInfoLeavesDependencyOrderingToTheModAnnotation() {
        JsonObject entry = modEntry();

        assertTrue("mcmod.info has no 'useDependencyInformation' field", entry.has("useDependencyInformation"));
        assertFalse(
            "useDependencyInformation must be false so FML parses @Mod.dependencies: the annotation carries "
                + "required-after:iChunUtil@[4.0.0,) (load order + version range) and the optional after:... entries, "
                + "while the mcmod.info list has no ordering qualifiers",
            entry.get("useDependencyInformation")
                .getAsBoolean());
    }

    @Test
    public void jitpackPublishesToMavenLocal() throws IOException {
        Path jitpack = Paths.get("jitpack.yml");

        assertTrue(
            "Missing " + jitpack.toAbsolutePath()
                + " - this test expects the Gradle test working directory to be the project root",
            Files.isRegularFile(jitpack));
        String config = new String(Files.readAllBytes(jitpack), StandardCharsets.UTF_8);

        assertTrue("jitpack.yml must publish artifacts: " + config, config.contains("publishToMavenLocal"));
        assertTrue("jitpack.yml must pin a JDK: " + config, config.contains("jdk:"));
    }

    private static String stringField(JsonObject entry, String name) {
        assertTrue("mcmod.info has no '" + name + "' field", entry.has(name));
        return entry.get(name)
            .getAsString();
    }

    private static JsonArray modList() {
        JsonObject root = root();

        assertTrue("mcmod.info has no 'modList' array", root.has("modList"));
        assertTrue(
            "'modList' must be an array",
            root.get("modList")
                .isJsonArray());
        return root.getAsJsonArray("modList");
    }

    private static JsonObject modEntry() {
        JsonArray modList = modList();

        assertTrue("mcmod.info has no mod entry", modList.size() > 0);
        assertTrue(
            "the first modList entry must be an object",
            modList.get(0)
                .isJsonObject());
        return modList.get(0)
            .getAsJsonObject();
    }

    private static JsonObject root() {
        InputStream stream = MetadataTest.class.getResourceAsStream("/mcmod.info");

        assertNotNull(
            "Missing classpath resource /mcmod.info - the test run needs build/resources/main on the classpath",
            stream);
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            // Gson 2.2.4: JsonParser is instantiated and only has parse(String|Reader|JsonReader), no static helpers.
            return new JsonParser().parse(reader)
                .getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError("Failed to read /mcmod.info from the classpath", e);
        }
    }
}
