package com.mrfuzzihead.sync.client.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.lwjgl.opengl.GL11;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Guards the PERF-15 construction-progress path: pixel selections are made from reusable index scratch arrays instead
 * of copying the coordinate lists and removing entries from the copies.
 */
public class ShellConstructorRenderAllocationTest {

    private MockedStatic<GL11> gl;

    @Before
    public void setUp() {
        this.gl = Mockito.mockStatic(GL11.class);
    }

    @After
    public void tearDown() {
        if (this.gl != null) {
            this.gl.close();
            this.gl = null;
        }
    }

    @Test
    public void constructionProgressDoesNotCopyOrMutateCoordinateLists() {
        ModelShellConstructor model = new ModelShellConstructor();
        model.bodyPixelCoords = new GuardedCoordinateList(model.bodyPixelCoords);
        model.armPixelCoords = new GuardedCoordinateList(model.armPixelCoords);
        model.headPixelCoords = new GuardedCoordinateList(model.headPixelCoords);
        replaceRenderersWithNoops(model);

        int bodySize = model.bodyPixelCoords.size();
        int armSize = model.armPixelCoords.size();
        int headSize = model.headPixelCoords.size();

        model.renderConstructionProgress(0.2F, 0.0F, false, true);
        model.renderConstructionProgress(0.8F, 0.0F, false, true);

        assertEquals(bodySize, model.bodyPixelCoords.size());
        assertEquals(armSize, model.armPixelCoords.size());
        assertEquals(headSize, model.headPixelCoords.size());
    }

    @Test
    public void constructionProgressSourceHasNoPerFrameListCopy() throws IOException {
        String source = new String(
            Files.readAllBytes(Paths.get("src/main/java/com/mrfuzzihead/sync/client/model/ModelShellConstructor.java")),
            StandardCharsets.UTF_8);
        int start = source.indexOf("public void renderConstructionProgress");
        assertFalse("renderConstructionProgress should exist in the source", start < 0);
        String renderPath = source.substring(start);

        assertFalse("construction progress must not allocate an ArrayList copy", renderPath.contains("new ArrayList"));
        assertFalse("construction progress must not remove from a list copy", renderPath.contains(".remove("));
        assertFalse("construction progress must not allocate per-frame index arrays", renderPath.contains("new int["));
    }

    @Test
    public void seededRandProducesDeterministicPixelSelections() {
        ModelShellConstructor model = new ModelShellConstructor();
        RecordingRenderer bodyPixel = new RecordingRenderer(model.modelBiped);
        model.bodyPixel = bodyPixel;
        replaceNonPixelRenderersWithNoops(model);

        List<String> firstBodyRun = recordSelection(model, bodyPixel, 0.2F, 13579L);
        List<String> secondBodyRun = recordSelection(model, bodyPixel, 0.2F, 13579L);
        assertFalse(firstBodyRun.isEmpty());
        assertEquals(firstBodyRun, secondBodyRun);

        List<String> firstArmHeadRun = recordSelection(model, bodyPixel, 0.8F, 13579L);
        List<String> secondArmHeadRun = recordSelection(model, bodyPixel, 0.8F, 13579L);
        assertFalse(firstArmHeadRun.isEmpty());
        assertEquals(firstArmHeadRun, secondArmHeadRun);
    }

    private static List<String> recordSelection(ModelShellConstructor model, RecordingRenderer bodyPixel, float prog,
        long seed) {
        model.rand = new Random(seed);
        bodyPixel.recorded.clear();
        model.renderConstructionProgress(prog, 0.0F, false, true);
        return new ArrayList<>(bodyPixel.recorded);
    }

    private static void replaceRenderersWithNoops(ModelShellConstructor model) {
        RecordingRenderer bodyPixel = new RecordingRenderer(model.modelBiped);
        model.bodyPixel = bodyPixel;
        replaceNonPixelRenderersWithNoops(model);
    }

    private static void replaceNonPixelRenderersWithNoops(ModelShellConstructor model) {
        model.bodyLayer = mock(ModelRenderer.class);
        model.armLayer = mock(ModelRenderer.class);
        model.headLayer = mock(ModelRenderer.class);
    }

    private static final class RecordingRenderer extends ModelRenderer {

        private final List<String> recorded = new ArrayList<>();

        private RecordingRenderer(ModelBase model) {
            super(model, 0, 0);
        }

        @Override
        public void render(float scale) {
            this.recorded.add(this.rotationPointX + "," + this.rotationPointY + "," + this.rotationPointZ);
        }
    }

    private static final class GuardedCoordinateList extends ArrayList<int[]> {

        private static final long serialVersionUID = 1L;

        private GuardedCoordinateList(Collection<int[]> source) {
            super(source);
        }

        @Override
        public Object[] toArray() {
            throw new AssertionError("Coordinate list must not be copied");
        }

        @Override
        public <T> T[] toArray(T[] target) {
            throw new AssertionError("Coordinate list must not be copied");
        }

        @Override
        public Iterator<int[]> iterator() {
            throw new AssertionError("Coordinate list must not be iterated");
        }

        @Override
        public int[] remove(int index) {
            throw new AssertionError("Coordinate list must not be mutated");
        }

        @Override
        public boolean remove(Object value) {
            throw new AssertionError("Coordinate list must not be mutated");
        }
    }
}
