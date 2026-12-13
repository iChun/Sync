package com.mrfuzzihead.sync.packet;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.junit.After;
import org.junit.Before;

import com.mrfuzzihead.sync.client.core.TickHandlerClient;
import com.mrfuzzihead.sync.common.Sync;
import com.mrfuzzihead.sync.common.core.CommonProxy;
import com.mrfuzzihead.sync.common.shell.ShellHandler;

import ichun.common.core.config.Config;

/**
 * Shared fixture for the packet suites. Installs a mocked {@link Config} and a mocked {@link CommonProxy} whose
 * client tick handler is a real {@link TickHandlerClient} (the packets read and write its public fields directly, so
 * a mock would hand out null collections).
 */
public abstract class PacketTestSupport {

    protected Config config;
    protected CommonProxy proxy;
    protected TickHandlerClient tickHandlerClient;

    @Before
    public void installPacketFixture() {
        config = mock(Config.class);
        Sync.config = config;

        tickHandlerClient = new TickHandlerClient();
        proxy = mock(CommonProxy.class);
        proxy.tickHandlerClient = tickHandlerClient;
        Sync.proxy = proxy;

        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
    }

    @After
    public void removePacketFixture() {
        Sync.config = null;
        Sync.proxy = null;
        ShellHandler.playerShells.clear();
        ShellHandler.syncInProgress.clear();
    }

    /** Builds a world mock whose provider reports the supplied dimension and name. */
    protected World mockWorld(int dimensionId, String dimensionName) {
        World world = mock(World.class);
        WorldProvider provider = mock(WorldProvider.class);
        provider.dimensionId = dimensionId;
        when(provider.getDimensionName()).thenReturn(dimensionName);
        setField(world, "provider", provider);
        return world;
    }

    /**
     * Assigns a field (including final instance fields such as {@code World.provider}) on a mock or real instance,
     * walking up the hierarchy so mock subclasses resolve their inherited fields.
     */
    protected static void setField(Object target, String fieldName, Object value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Unable to set field " + fieldName, e);
            }
        }
        throw new IllegalArgumentException("Unknown field " + fieldName + " on " + target.getClass());
    }
}
