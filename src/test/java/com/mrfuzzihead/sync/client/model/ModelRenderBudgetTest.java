package com.mrfuzzihead.sync.client.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Arrays;
import java.util.Random;

import net.minecraft.client.model.ModelRenderer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.lwjgl.opengl.GL11;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

/**
 * Guards the per-frame rendering budgets of {@link ModelPixel}: shatter/jitter random factors are precomputed once
 * per model (and refreshed if the public {@code rand} field is replaced), and the matrix call counts stay within the
 * pinned per-frame baseline.
 */
public class ModelRenderBudgetTest {

    private MockedStatic<GL11> gl;
    private int pushes;
    private int pops;
    private int translates;
    private int rotateFs;
    private int rotateDs;
    private int scales;

    @Before
    public void setUp() {
        this.resetMatrixCounters();
        this.gl = Mockito.mockStatic(GL11.class);
        this.gl.when(() -> GL11.glPushMatrix())
            .thenAnswer(invocation -> {
                this.pushes++;
                return null;
            });
        this.gl.when(() -> GL11.glPopMatrix())
            .thenAnswer(invocation -> {
                this.pops++;
                return null;
            });
        this.gl.when(() -> GL11.glTranslatef(0.0F, 0.0F, 0.0F))
            .thenAnswer(invocation -> {
                this.translates++;
                return null;
            });
        this.gl.when(() -> GL11.glRotatef(0.0F, 0.0F, 0.0F, 0.0F))
            .thenAnswer(invocation -> {
                this.rotateFs++;
                return null;
            });
        this.gl.when(() -> GL11.glRotated(0.0, 0.0, 0.0, 0.0))
            .thenAnswer(invocation -> {
                this.rotateDs++;
                return null;
            });
        this.gl.when(() -> GL11.glScalef(0.0F, 0.0F, 0.0F))
            .thenAnswer(invocation -> {
                this.scales++;
                return null;
            });
    }

    @After
    public void tearDown() {
        if (this.gl != null) {
            this.gl.close();
            this.gl = null;
        }
    }

    @Test
    public void renderLimbUsesPrecomputedRandomAndPinnedMatrixBudget() {
        ModelPixel model = new ModelPixel();
        ModelRenderer noopRenderer = mock(ModelRenderer.class);
        Arrays.fill(model.modelHead, noopRenderer);
        Arrays.fill(model.modelBody, noopRenderer);
        Arrays.fill(model.modelLimb, noopRenderer);
        Arrays.fill(model.modelLimbMirrored, noopRenderer);

        CountingRandom random = new CountingRandom(123456L);
        model.rand = random;

        for (int limb = 0; limb < 6; limb++) {
            model.renderLimb(25, limb, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.1F, 0.0F);
        }
        assertTrue("The first frame should consume the one-time precompute draws", random.nextFloatCalls > 0);

        random.reset();
        this.resetMatrixCounters();
        for (int limb = 0; limb < 6; limb++) {
            model.renderLimb(25, limb, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.1F, 0.0F);
        }

        assertEquals("Warm frame must not call Random.nextFloat", 0, random.nextFloatCalls);
        assertEquals("Warm frame must not call Random.nextInt", 0, random.nextIntCalls);

        // Six outer push/pop pairs plus one pair per surface voxel (4 limbs * 152 + body 264 + head 296 = 1168).
        assertTrue("glPushMatrix calls: " + this.pushes, this.pushes <= 1174);
        assertTrue("glPopMatrix calls: " + this.pops, this.pops <= 1174);
        // Three translate calls per drawn-by-loop pixel: limb offset, bob, fractional-position offset.
        assertTrue("glTranslatef calls: " + this.translates, this.translates <= 3504);
        // Six limb yaw rotations plus one pitch rotation per head pixel.
        assertTrue("glRotatef calls: " + this.rotateFs, this.rotateFs <= 302);
        // Four limb types rotate each surface pixel around X.
        assertTrue("glRotated calls: " + this.rotateDs, this.rotateDs <= 608);
        assertEquals("renderLimb should not scale the matrix", 0, this.scales);
    }

    @Test
    public void replacingRandRebuildsPrecomputedFactorsDeterministically() {
        ModelPixel first = new ModelPixel();
        ModelPixel second = new ModelPixel();
        ModelRenderer noopRenderer = mock(ModelRenderer.class);
        Arrays.fill(first.modelHead, noopRenderer);
        Arrays.fill(second.modelHead, noopRenderer);

        CountingRandom firstRandom = new CountingRandom(9876L);
        CountingRandom secondRandom = new CountingRandom(9876L);
        first.rand = firstRandom;
        second.rand = secondRandom;

        first.renderLimb(25, 5, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.1F, 0.0F);
        second.renderLimb(25, 5, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.1F, 0.0F);
        assertEquals(firstRandom.nextFloatCalls, secondRandom.nextFloatCalls);

        // Replacing rand with another seeded instance must trigger a fresh precompute on the next render.
        CountingRandom replacement = new CountingRandom(9876L);
        first.rand = replacement;
        first.renderLimb(25, 5, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.1F, 0.0F);
        assertEquals(
            "Replacing rand should re-run the precompute",
            firstRandom.nextFloatCalls,
            replacement.nextFloatCalls);
    }

    private void resetMatrixCounters() {
        this.pushes = 0;
        this.pops = 0;
        this.translates = 0;
        this.rotateFs = 0;
        this.rotateDs = 0;
        this.scales = 0;
    }

    private static final class CountingRandom extends Random {

        private static final long serialVersionUID = 1L;

        private int nextFloatCalls;
        private int nextIntCalls;

        private CountingRandom(long seed) {
            super(seed);
        }

        @Override
        public float nextFloat() {
            this.nextFloatCalls++;
            return super.nextFloat();
        }

        @Override
        public int nextInt(int bound) {
            this.nextIntCalls++;
            return super.nextInt(bound);
        }

        private void reset() {
            this.nextFloatCalls = 0;
            this.nextIntCalls = 0;
        }
    }
}
