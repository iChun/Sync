package com.mrfuzzihead.sync.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Enforces the bytecode-access policy recorded in {@code docs/CODEBASE-AUDIT.md}: runtime patches belong in the mixin
 * package, never in ordinary production code.
 * <p>
 * This is a source-level guard rather than a classpath scan: the point is to stop a reviewer from re-introducing a
 * private-field reflection helper, a coremod transformer or an access-transformer file without the mixin
 * infrastructure noticing. {@code Class.forName} is deliberately allowed — the IMC treadmill API resolves a class
 * name by contract, not to bypass encapsulation. The one legitimate {@code IFMLLoadingPlugin} is the mixin bootstrap
 * itself ({@code mixins/EarlyMixinsLoader}).
 * </p>
 */
public class ReflectionPolicyTest {

    private static final List<String> FORBIDDEN_TOKENS = Arrays.asList(
        "ObfuscationReflectionHelper",
        "java.lang.reflect",
        "setAccessible(",
        "getDeclaredField(",
        "getDeclaredMethod(",
        "getDeclaredConstructor(",
        "org.objectweb.asm",
        "ClassReader",
        "ClassWriter",
        "IClassTransformer",
        "getAccessTransformerClass");

    @Test
    public void productionSourcesUseNoReflectionOrAsm() throws IOException {
        Path sourceRoot = Paths.get("src/main/java");
        assertTrue("production source root must exist: " + sourceRoot.toAbsolutePath(), Files.isDirectory(sourceRoot));

        List<String> violations = new ArrayList<>();
        List<Path> sources = collectSources(sourceRoot);
        assertTrue("no production sources found under " + sourceRoot.toAbsolutePath(), !sources.isEmpty());

        for (Path source : sources) {
            String text = new String(Files.readAllBytes(source), StandardCharsets.UTF_8);
            boolean isMixinBootstrap = source.getFileName()
                .toString()
                .equals("EarlyMixinsLoader.java");

            for (String token : FORBIDDEN_TOKENS) {
                // IFMLLoadingPlugin requires this override; the bootstrap returns null. No other file may declare it.
                if (isMixinBootstrap && token.equals("getAccessTransformerClass")) {
                    continue;
                }
                if (text.contains(token)) {
                    violations.add(source + " contains " + token);
                }
            }

            // The mixin bootstrap is the one allowed IFMLLoadingPlugin; nothing else may claim to be a coremod.
            if (text.contains("IFMLLoadingPlugin") && !isMixinBootstrap) {
                violations.add(source + " implements a coremod outside the mixin package");
            }
        }

        assertTrue("runtime access must go through a mixin, not reflection/ASM: " + violations, violations.isEmpty());
    }

    @Test
    public void mixinConfigsArePackagedForBothPhases() {
        JsonObject main = readConfig("/mixins.sync.json");
        assertEquals(
            "com.mrfuzzihead.sync.mixins",
            main.get("package")
                .getAsString());
        assertEquals(
            "mixins.sync.refmap.json",
            main.get("refmap")
                .getAsString());

        JsonObject early = readConfig("/mixins.sync.early.json");
        assertEquals(
            "com.mrfuzzihead.sync.mixins.early",
            early.get("package")
                .getAsString());
        assertEquals(
            "mixins.sync.refmap.json",
            early.get("refmap")
                .getAsString());
        assertEquals(
            "JAVA_8",
            early.get("compatibilityLevel")
                .getAsString());
        assertTrue(
            early.get("required")
                .getAsBoolean());
    }

    @Test
    public void theEarlyLoaderRegistersTheClientAccessor() throws IOException {
        String loader = readSource("src/main/java/com/mrfuzzihead/sync/mixins/EarlyMixinsLoader.java");
        assertTrue(loader.contains("implements IFMLLoadingPlugin, IEarlyMixinLoader"));
        assertTrue(loader.contains("return \"mixins.sync.early.json\";"));
        assertTrue(loader.contains("IMixins.getEarlyMixins(Mixins.class, loadedCoreMods)"));

        String mixins = readSource("src/main/java/com/mrfuzzihead/sync/mixins/Mixins.java");
        assertTrue(mixins.contains("Phase.EARLY"));
        assertTrue(mixins.contains("addClientMixins(\"ThreadDownloadImageDataAccessor\")"));
    }

    @Test
    public void theAccessorMixinTargetsTheDownloadedImage() throws IOException {
        String source = readSource(
            "src/main/java/com/mrfuzzihead/sync/mixins/early/ThreadDownloadImageDataAccessor.java");
        assertTrue(source.contains("@Mixin(ThreadDownloadImageData.class)"));
        assertTrue(source.contains("@Accessor(\"bufferedImage\")"));
        assertTrue(source.contains("public interface ThreadDownloadImageDataAccessor"));
    }

    private static JsonObject readConfig(String resource) {
        InputStream stream = ReflectionPolicyTest.class.getResourceAsStream(resource);
        assertNotNull(resource + " must be on the classpath (processed resources)", stream);

        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader)
                .getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read " + resource, e);
        }
    }

    private static String readSource(String path) throws IOException {
        Path file = Paths.get(path);
        assertTrue("source must exist: " + file.toAbsolutePath(), Files.isRegularFile(file));
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static List<Path> collectSources(Path root) throws IOException {
        List<Path> sources = new ArrayList<>();
        try (java.util.stream.Stream<Path> stream = Files.walk(root)) {
            stream.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .forEach(sources::add);
        }
        return sources;
    }
}
