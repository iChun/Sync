package com.mrfuzzihead.sync.client.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.After;
import org.junit.Test;

import com.mrfuzzihead.sync.client.entity.EntityShellDestruction;
import com.mrfuzzihead.sync.client.model.ModelPixel;

/**
 * Headless checks for the destruction renderer's shared model and bounded skin texture caches. Real GL deletes are
 * replaced with a recording seam so eviction and disconnect cleanup can be observed without an OpenGL context.
 */
public class RenderShellDestructionTest {

    private static final class RecordingRenderer extends RenderShellDestruction {

        private final List<Integer> deletedTextures = new ArrayList<>();

        @Override
        protected void deleteTexture(int textureId) {
            this.deletedTextures.add(textureId);
        }
    }

    @After
    public void clearCaches() {
        RenderShellDestruction.clearSkinCaches();
    }

    @Test
    public void rendererInstancesShareTheSingleModelInstance() {
        RecordingRenderer first = new RecordingRenderer();
        RecordingRenderer second = new RecordingRenderer();

        assertSame(RenderShellDestruction.SHARED_MODEL, first.model);
        assertSame(first.model, second.model);
    }

    @Test
    public void destructionEntityDeclaresNoModelField() {
        try {
            Field field = EntityShellDestruction.class.getDeclaredField("model");
            fail("EntityShellDestruction still declares a per-entity model field: " + field);
        } catch (NoSuchFieldException expected) {
            // expected: the model lives only on the renderer
        }

        for (Field field : EntityShellDestruction.class.getDeclaredFields()) {
            assertFalse(
                "unexpected ModelPixel field on entity: " + field,
                ModelPixel.class.isAssignableFrom(field.getType()));
        }
    }

    @Test
    public void constructingDestructionEntitiesIsHeadlessSafe() {
        World world = mockWorld();
        EntityShellDestruction first = new EntityShellDestruction(world);
        EntityShellDestruction second = new EntityShellDestruction(
            world,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            new ResourceLocation("sync", "textures/icon/home.png"));

        assertNotNull(first);
        assertNotNull(second);
        assertNotNull(RenderShellDestruction.SHARED_MODEL);
    }

    @Test
    public void cacheEvictsOldestEntryAndDeletesItsTextures() {
        RecordingRenderer renderer = new RecordingRenderer();

        for (int i = 0; i < RenderShellDestruction.MAX_RESTITCHED_SKINS; i++) {
            ResourceLocation key = new ResourceLocation("sync", "skin_" + i);
            int[] ids = idsFor(i);
            renderer.putCachedSkin(key, new BufferedImage[4], ids);
        }

        assertEquals(RenderShellDestruction.MAX_RESTITCHED_SKINS, renderer.restitchedSkins.size());
        assertEquals(RenderShellDestruction.MAX_RESTITCHED_SKINS, renderer.restitchedSkinsId.size());

        ResourceLocation oldest = new ResourceLocation("sync", "skin_0");
        ResourceLocation extra = new ResourceLocation("sync", "skin_extra");
        int[] extraIds = { 900, 901, 902, 903 };
        renderer.putCachedSkin(extra, new BufferedImage[4], extraIds);

        assertEquals(RenderShellDestruction.MAX_RESTITCHED_SKINS, renderer.restitchedSkins.size());
        assertEquals(RenderShellDestruction.MAX_RESTITCHED_SKINS, renderer.restitchedSkinsId.size());
        assertFalse(renderer.restitchedSkins.containsKey(oldest));
        assertFalse(renderer.restitchedSkinsId.containsKey(oldest));
        assertTrue(renderer.restitchedSkins.containsKey(extra));
        assertTrue(renderer.restitchedSkinsId.containsKey(extra));
        // Texture id 0 means "no texture" and is skipped by the delete seam; the positive ids of the evicted entry go.
        assertEquals(Arrays.asList(1, 2, 3), renderer.deletedTextures);
    }

    @Test
    public void cacheAccessOrderKeepsRecentlyUsedEntries() {
        RecordingRenderer renderer = new RecordingRenderer();
        for (int i = 0; i < RenderShellDestruction.MAX_RESTITCHED_SKINS; i++) {
            ResourceLocation key = new ResourceLocation("sync", "skin_" + i);
            renderer.putCachedSkin(key, new BufferedImage[4], idsFor(i));
        }

        ResourceLocation first = new ResourceLocation("sync", "skin_0");
        renderer.restitchedSkins.get(first);
        renderer.restitchedSkinsId.get(first);

        ResourceLocation extra = new ResourceLocation("sync", "skin_extra");
        renderer.putCachedSkin(extra, new BufferedImage[4], new int[] { 910, 911, 912, 913 });

        assertTrue(renderer.restitchedSkins.containsKey(first));
        assertFalse(renderer.restitchedSkins.containsKey(new ResourceLocation("sync", "skin_1")));
        assertEquals(Arrays.asList(4, 5, 6, 7), renderer.deletedTextures);
    }

    @Test
    public void clearSkinCachesDeletesEveryIdAndEmptiesBothCaches() {
        RecordingRenderer first = new RecordingRenderer();
        RecordingRenderer second = new RecordingRenderer();
        first.putCachedSkin(new ResourceLocation("sync", "skin_a"), new BufferedImage[4], new int[] { 10, 11, 12, 13 });
        second
            .putCachedSkin(new ResourceLocation("sync", "skin_b"), new BufferedImage[4], new int[] { 20, 21, 22, 23 });

        RenderShellDestruction.clearSkinCaches();

        assertTrue(first.restitchedSkins.isEmpty());
        assertTrue(first.restitchedSkinsId.isEmpty());
        assertTrue(second.restitchedSkins.isEmpty());
        assertTrue(second.restitchedSkinsId.isEmpty());
        assertTrue(first.deletedTextures.containsAll(Arrays.asList(10, 11, 12, 13)));
        assertTrue(second.deletedTextures.containsAll(Arrays.asList(20, 21, 22, 23)));
    }

    @Test
    public void replacingAnEntryDeletesItsPreviousIds() {
        RecordingRenderer renderer = new RecordingRenderer();
        ResourceLocation key = new ResourceLocation("sync", "skin_a");
        renderer.putCachedSkin(key, new BufferedImage[4], new int[] { 1, 2, 3, 4 });
        renderer.putCachedSkin(key, new BufferedImage[4], new int[] { 5, 6, 7, 8 });

        assertEquals(1, renderer.restitchedSkins.size());
        assertEquals(1, renderer.restitchedSkinsId.size());
        assertEquals(Arrays.asList(1, 2, 3, 4), renderer.deletedTextures);
    }

    private static int[] idsFor(int index) {
        int base = index * 4;
        return new int[] { base, base + 1, base + 2, base + 3 };
    }

    private static World mockWorld() {
        World world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = 0;
        try {
            Field field = World.class.getDeclaredField("provider");
            field.setAccessible(true);
            field.set(world, provider);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to install the world provider", e);
        }
        return world;
    }
}
