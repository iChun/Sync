package com.mrfuzzihead.sync.client.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

import org.junit.After;
import org.junit.Test;
import org.lwjgl.opengl.GL11;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.shell.ShellState;

/**
 * Guards the safe PERF-11 / PERF-12 radial render reductions: the home icon quads keep the exact label-space
 * transforms while sharing one texture bind and one tessellator draw, and the hideGUI / color-material / alpha-test
 * toggles stay hoisted out of the per-shell entity render.
 */
public class TickHandlerClientRadialRenderTest {

    private static final double EPSILON = 0.0000001;

    private MockedStatic<GL11> gl;

    @After
    public void tearDown() {
        if (this.gl != null) {
            this.gl.close();
            this.gl = null;
        }
    }

    @Test
    public void collectHomeIconVerticesUsesLabelTransformsForEachHomeShell() {
        List<ShellState> shells = new ArrayList<>();
        ShellState firstHome = shell();
        firstHome.isHome = true;
        ShellState plain = shell();
        ShellState secondHome = shell();
        secondHome.isHome = true;
        shells.add(firstHome);
        shells.add(plain);
        shells.add(secondHome);

        int[] posX = { 100, 200, 300 };
        int[] posY = { 80, 50, 20 };

        List<double[]> withCoordinates = TickHandlerClient.collectHomeIconVertices(shells, posX, posY, 2);
        assertEquals(8, withCoordinates.size());
        double scale = 0.75 * 0.75;
        assertQuad(withCoordinates, 0, 100, 80, scale);
        assertQuad(withCoordinates, 4, 300, 20, scale);

        List<double[]> labelsOnly = TickHandlerClient.collectHomeIconVertices(shells, posX, posY, 1);
        assertEquals(8, labelsOnly.size());
        assertQuad(labelsOnly, 0, 100, 80, 0.75);
        assertQuad(labelsOnly, 4, 300, 20, 0.75);

        assertTrue(
            TickHandlerClient.collectHomeIconVertices(shells, posX, posY, 0)
                .isEmpty());
    }

    @Test
    public void batchedHomeIconDrawBindsTextureAndDrawsOnceForManyShells() {
        this.gl = Mockito.mockStatic(GL11.class);

        int homeCount = 5;
        List<ShellState> shells = new ArrayList<>();
        int[] posX = new int[homeCount];
        int[] posY = new int[homeCount];
        for (int i = 0; i < homeCount; i++) {
            ShellState state = shell();
            state.isHome = true;
            shells.add(state);
            posX[i] = 40 + i * 25;
            posY[i] = 60 + i * 10;
        }

        List<double[]> vertices = TickHandlerClient.collectHomeIconVertices(shells, posX, posY, 1);
        assertEquals(homeCount * 4, vertices.size());

        TextureManager textureManager = mock(TextureManager.class);
        ResourceLocation homeTexture = new ResourceLocation("sync", "textures/icon/home.png");
        Tessellator tessellator = mock(Tessellator.class);

        TickHandlerClient.drawHomeIconBatch(textureManager, homeTexture, tessellator, vertices);

        verify(textureManager, times(1)).bindTexture(homeTexture);
        verify(tessellator, times(1)).startDrawingQuads();
        verify(tessellator, times(homeCount * 4))
            .addVertexWithUV(anyDouble(), anyDouble(), anyDouble(), anyDouble(), anyDouble());
        verify(tessellator, times(1)).draw();
        this.gl.verify(() -> GL11.glEnable(3042), times(1));
        this.gl.verify(() -> GL11.glDisable(3042), times(1));
        this.gl.verify(() -> GL11.glColor4f(0.95F, 0.95F, 0.95F, 1.0F), times(1));
    }

    @Test
    public void radialFrameHoistsHideGuiAndRenderStateOutOfPerShellRender() throws IOException {
        String source = new String(
            Files.readAllBytes(Paths.get("src/main/java/com/mrfuzzihead/sync/client/core/TickHandlerClient.java")),
            StandardCharsets.UTF_8);
        String renderTick = extractMethod(source, "public void renderTick(RenderTickEvent event)");
        String entity = extractMethod(source, "private void drawEntityOnScreen(");

        assertFalse("hideGUI must not be toggled per shell", entity.contains("hideGUI"));
        assertEquals(1, countOccurrences(renderTick, "boolean hideGui = mc.gameSettings.hideGUI;"));
        assertEquals(1, countOccurrences(renderTick, "mc.gameSettings.hideGUI = true;"));
        assertEquals(1, countOccurrences(renderTick, "mc.gameSettings.hideGUI = hideGui;"));

        assertFalse("color material must not be enabled per shell", entity.contains("GL11.glEnable(2903)"));
        assertFalse("alpha test must not be disabled per shell", entity.contains("GL11.glDisable(3008)"));
        assertFalse("alpha test must not be restored per shell", entity.contains("GL11.glEnable(3008)"));
        int hoistStart = renderTick.indexOf("boolean hideGui = mc.gameSettings.hideGUI;");
        int hoistEnd = renderTick.indexOf("mc.gameSettings.hideGUI = hideGui;");
        assertTrue(hoistStart >= 0 && hoistEnd > hoistStart);
        assertEquals(1, countOccurrences(renderTick, "GL11.glEnable(2903);"));
        assertEquals(1, countOccurrences(renderTick, "GL11.glDisable(3008);"));
        // Another glEnable(3008) restores the background cutout earlier in the frame; the radial hoist's restore is
        // the first one after the hoisted disable.
        assertTrue(renderTick.indexOf("GL11.glEnable(3008);", hoistStart) > hoistStart);

        // Standard item lighting still wraps the per-shell entity rotation pair.
        assertTrue(entity.contains("RenderHelper.enableStandardItemLighting();"));
        assertTrue(entity.contains("RenderHelper.disableStandardItemLighting();"));

        String shellInfo = extractMethod(source, "private void drawShellInfo(");
        String construction = extractMethod(source, "private void drawShellConstructionPercentage(");
        assertFalse(shellInfo.contains("txHome"));
        assertFalse(shellInfo.contains("addVertexWithUV"));
        assertFalse(shellInfo.contains("GL11.glEnable(3042)"));
        assertFalse(shellInfo.contains("GL11.glDisable(3042)"));
        assertFalse(construction.contains("GL11.glEnable(3042)"));
        assertFalse(construction.contains("GL11.glDisable(3042)"));

        String homeIcons = extractMethod(source, "private void drawHomeIcons(");
        String batch = extractMethod(source, "static void drawHomeIconBatch(");
        assertTrue(homeIcons.contains("drawHomeIconBatch("));
        assertEquals(1, countOccurrences(batch, "textureManager.bindTexture(homeTexture);"));
        assertEquals(1, countOccurrences(batch, "tessellator.startDrawingQuads();"));
        assertEquals(1, countOccurrences(batch, "tessellator.draw();"));
    }

    private static void assertQuad(List<double[]> vertices, int index, int posX, int posY, double scale) {
        double x = posX + 10.5 * scale;
        double y = posY - 10.5 * scale;
        double size = 12.0 * scale;
        double z = 150.0;
        assertVertex(vertices.get(index), x, y + size, z, 0.0, 0.999);
        assertVertex(vertices.get(index + 1), x + size, y + size, z, 1.0, 0.999);
        assertVertex(vertices.get(index + 2), x + size, y, z, 1.0, 0.0);
        assertVertex(vertices.get(index + 3), x, y, z, 0.0, 0.0);
    }

    private static void assertVertex(double[] vertex, double x, double y, double z, double u, double v) {
        assertEquals(x, vertex[0], EPSILON);
        assertEquals(y, vertex[1], EPSILON);
        assertEquals(z, vertex[2], EPSILON);
        assertEquals(u, vertex[3], EPSILON);
        assertEquals(v, vertex[4], EPSILON);
    }

    private static ShellState shell() {
        return new ShellState(1, 64, 0, 0);
    }

    private static String extractMethod(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue("missing method: " + signature, start >= 0);
        int braceStart = source.indexOf('{', start);
        assertTrue("missing method body: " + signature, braceStart >= 0);
        int depth = 0;
        for (int i = braceStart; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(start, i + 1);
                }
            }
        }
        throw new AssertionError("unterminated method: " + signature);
    }

    private static int countOccurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }
}
