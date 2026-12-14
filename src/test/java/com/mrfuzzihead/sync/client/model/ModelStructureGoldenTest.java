package com.mrfuzzihead.sync.client.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.client.model.ModelBase;

import org.junit.Test;

/**
 * Golden-structure tests for the four hand-built models. Each model is flattened by {@link ModelStructureDump} into a
 * canonical description of every renderer, rotation and box, hashed with SHA-256, and compared against a checked-in
 * golden line.
 * <p>
 * This is the equivalence oracle for the model refactor: the goldens were generated from the code before
 * {@code ModelShellBase} was extracted and the {@code ModelPixel} builders were de-duplicated. Any change to a
 * renderer, a rotation, a box or a texture coordinate changes the hash, so the refactor has to be genuinely
 * behaviour-preserving rather than merely compiling.
 * </p>
 * <p>
 * The models are only constructed, never rendered, so no OpenGL context is needed. On a mismatch the actual dump is
 * written to {@code build/model-dump/<name>.txt} for a line-by-line diff.
 * </p>
 */
public class ModelStructureGoldenTest {

    @Test
    public void modelShellConstructorStructureIsUnchanged() {
        assertGolden("ModelShellConstructor", new ModelShellConstructor());
    }

    @Test
    public void modelShellStorageStructureIsUnchanged() {
        assertGolden("ModelShellStorage", new ModelShellStorage());
    }

    @Test
    public void modelTreadmillStructureIsUnchanged() {
        assertGolden("ModelTreadmill", new ModelTreadmill());
    }

    @Test
    public void modelPixelStructureIsUnchanged() {
        assertGolden("ModelPixel", new ModelPixel());
    }

    private static void assertGolden(String name, ModelBase model) {
        String dump = ModelStructureDump.dump(model);
        String actual = "sha256=" + ModelStructureDump.sha256(dump)
            + " renderers="
            + ModelStructureDump.rendererCount(model)
            + " boxes="
            + ModelStructureDump.boxCount(model);
        String expected = readGolden(name);

        if (!expected.equals(actual)) {
            writeActualDump(name, dump);
            assertEquals(
                "The renderer structure of " + name
                    + " changed. The full canonical dump was written to "
                    + "build/model-dump/"
                    + name
                    + ".txt for comparison with the golden file.",
                expected,
                actual);
        }
    }

    private static String readGolden(String name) {
        String path = "/model-golden/" + name + ".txt";
        InputStream stream = ModelStructureGoldenTest.class.getResourceAsStream(path);
        assertNotNull(
            "Missing classpath resource " + path + " - the test run needs build/resources/test on the classpath",
            stream);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read " + path, e);
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // Reading a classpath resource; nothing useful to do on close failure.
            }
        }
    }

    private static void writeActualDump(String name, String dump) {
        try {
            File file = new File("build/model-dump/" + name + ".txt");
            File parent = file.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            Files.write(file.toPath(), dump.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Unable to write the actual model dump for " + name, e);
        }
    }
}
