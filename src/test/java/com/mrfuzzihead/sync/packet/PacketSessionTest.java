package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;

import net.minecraftforge.common.config.Property;

import org.junit.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.Sync;
import com.mrfuzzihead.sync.common.packet.PacketSession;

import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class PacketSessionTest extends PacketTestSupport {

    @Test
    public void roundTripsAllFourSessionValues() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(640);
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(0);
        when(config.getSessionInt("hardMode")).thenReturn(1);

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        assertEquals(20, buffer.readableBytes());

        new PacketSession().readFrom(buffer, Side.CLIENT);

        verify(config).updateSession("shellConstructionPowerRequirement", 640);
        verify(config).updateSession("allowCrossDimensional", 1);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 0);
        verify(config).updateSession("hardMode", 1);
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    public void writeToReadsEachSessionKeyExactlyOnceInOrder() {
        when(config.getSessionInt(Mockito.anyString())).thenReturn(7);
        ByteBuf buffer = Unpooled.buffer();

        new PacketSession().writeTo(buffer, Side.CLIENT);

        InOrder order = Mockito.inOrder(config);
        order.verify(config)
            .getSessionInt("shellConstructionPowerRequirement");
        order.verify(config)
            .getSessionInt("allowCrossDimensional");
        order.verify(config)
            .getSessionInt("overrideDeathIfThereAreAvailableShells");
        order.verify(config)
            .getSessionInt("hardMode");
        verify(config, times(4)).getSessionInt(Mockito.anyString());
        assertEquals(20, buffer.readableBytes());
    }

    @Test
    public void readFromDecodesValuesInDeclarationOrder() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);

        new PacketSession().readFrom(buffer, Side.CLIENT);

        InOrder order = Mockito.inOrder(config);
        order.verify(config)
            .updateSession(eq("shellConstructionPowerRequirement"), eq(11));
        order.verify(config)
            .updateSession(eq("allowCrossDimensional"), eq(22));
        order.verify(config)
            .updateSession(eq("overrideDeathIfThereAreAvailableShells"), eq(33));
        order.verify(config)
            .updateSession(eq("hardMode"), eq(44));
        verify(config, times(4)).updateSession(Mockito.anyString(), anyInt());
    }

    @Test
    public void executeRemapsTheHardModeRecipe() {
        try (MockedStatic<Sync> sync = Mockito.mockStatic(Sync.class)) {
            new PacketSession().execute(Side.CLIENT, null);

            sync.verify(Sync::mapHardmodeRecipe);
        }
    }

    @Test
    public void serverSideDecodeDoesNotMutateTheSession() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(0);
        buffer.writeInt(1);
        buffer.writeInt(0);
        buffer.writeInt(1);

        new PacketSession().readFrom(buffer, Side.SERVER);

        assertEquals(0, buffer.readableBytes());
        verify(config, never()).updateSession(anyString(), anyInt());
    }

    @Test
    public void serverSideExecuteDoesNotRemapTheRecipe() {
        try (MockedStatic<Sync> sync = Mockito.mockStatic(Sync.class)) {
            new PacketSession().execute(Side.SERVER, null);

            sync.verify(Sync::mapHardmodeRecipe, never());
        }
    }

    @Test
    public void serverSideDecodeStillConsumesTheWholePayload() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);
        buffer.writeInt(0);
        buffer.writeInt(9999);

        new PacketSession().readFrom(buffer, Side.SERVER);

        // Exactly the prefix and the empty list count must be drained, leaving the trailing sentinel for the caller.
        assertEquals(4, buffer.readableBytes());
        assertEquals(9999, buffer.readInt());
        assertEquals(0, buffer.readableBytes());
        verify(config, never()).updateSession(anyString(), anyInt());
    }

    @Test
    public void everyIntegerSessionOptionIsSentAndAppliedOnTheClient() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(640);
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(1);
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(0);
        when(config.getSessionInt("hardMode")).thenReturn(1);
        config.sessionProps = new ArrayList<Property>();
        config.sessionProps.add(new Property("ratioRF", "80", Property.Type.INTEGER));
        config.sessionProps.add(new Property("allowChunkLoading", "1", Property.Type.INTEGER));
        config.sessionProps.add(new Property("dimensionBlacklist", "7,9", Property.Type.STRING));
        config.sessionProps.add(new Property("hardMode", "0", Property.Type.INTEGER));

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        verify(config).updateSession("shellConstructionPowerRequirement", 640);
        verify(config).updateSession("allowCrossDimensional", 1);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 0);
        verify(config).updateSession("hardMode", 1);
        verify(config).updateSession("ratioRF", 80);
        verify(config).updateSession("allowChunkLoading", 1);
        verify(config, never()).updateSession(eq("dimensionBlacklist"), anyInt());
        verify(config, times(6)).updateSession(anyString(), anyInt());
    }

    @Test
    public void aFourIntPayloadFromAnOldServerStillAppliesTheLegacyOptions() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);

        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        verify(config).updateSession("shellConstructionPowerRequirement", 11);
        verify(config).updateSession("allowCrossDimensional", 22);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 33);
        verify(config).updateSession("hardMode", 44);
        verify(config, times(4)).updateSession(anyString(), anyInt());
    }

    @Test
    public void theServerSideDrainsTheListWithoutApplyingIt() {
        when(config.getSessionInt(Mockito.anyString())).thenReturn(5);
        config.sessionProps = new ArrayList<Property>();
        config.sessionProps.add(new Property("ratioRF", "80", Property.Type.INTEGER));
        config.sessionProps.add(new Property("allowChunkLoading", "1", Property.Type.INTEGER));

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        new PacketSession().readFrom(buffer, Side.SERVER);

        assertEquals(0, buffer.readableBytes());
        verify(config, never()).updateSession(anyString(), anyInt());
    }

    @Test
    public void anOutOfRangeCountIsIgnored() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);
        buffer.writeInt(9999);
        buffer.writeInt(12345);

        new PacketSession().readFrom(buffer, Side.CLIENT);

        verify(config).updateSession("shellConstructionPowerRequirement", 11);
        verify(config).updateSession("allowCrossDimensional", 22);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 33);
        verify(config).updateSession("hardMode", 44);
        verify(config, times(4)).updateSession(anyString(), anyInt());
    }

    @Test
    public void nullAndNonIntegerPropertiesAreSkipped() {
        config.sessionProps = new ArrayList<Property>();
        config.sessionProps.add(null);
        config.sessionProps.add(new Property("dimensionBlacklist", "7,9", Property.Type.STRING));
        config.sessionProps.add(new Property("ratioRF", "80", Property.Type.INTEGER));

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        verify(config).updateSession("ratioRF", 80);
        verify(config, never()).updateSession(eq("dimensionBlacklist"), anyInt());
        verify(config, times(5)).updateSession(anyString(), anyInt());
    }

    @Test
    public void legacyPropertyNamesAreSkippedEvenWhenTheyCollideWithThePrefix() {
        when(config.getSessionInt("shellConstructionPowerRequirement")).thenReturn(11);
        when(config.getSessionInt("allowCrossDimensional")).thenReturn(22);
        when(config.getSessionInt("overrideDeathIfThereAreAvailableShells")).thenReturn(33);
        when(config.getSessionInt("hardMode")).thenReturn(44);
        config.sessionProps = new ArrayList<Property>();
        config.sessionProps.add(new Property("shellConstructionPowerRequirement", "99", Property.Type.INTEGER));
        config.sessionProps.add(new Property("allowCrossDimensional", "98", Property.Type.INTEGER));
        config.sessionProps.add(new Property("overrideDeathIfThereAreAvailableShells", "97", Property.Type.INTEGER));
        config.sessionProps.add(new Property("hardMode", "96", Property.Type.INTEGER));
        config.sessionProps.add(new Property("ratioRF", "80", Property.Type.INTEGER));

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        verify(config).updateSession("shellConstructionPowerRequirement", 11);
        verify(config).updateSession("allowCrossDimensional", 22);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 33);
        verify(config).updateSession("hardMode", 44);
        verify(config).updateSession("ratioRF", 80);
        verify(config, never()).updateSession("hardMode", 96);
        verify(config, times(5)).updateSession(anyString(), anyInt());
    }

    @Test
    public void propertyCountIsCappedAtMaxEntries() {
        when(config.getSessionInt(Mockito.anyString())).thenReturn(0);
        config.sessionProps = new ArrayList<Property>();
        for (int i = 0; i < 258; i++) {
            config.sessionProps.add(new Property("p" + i, Integer.toString(i), Property.Type.INTEGER));
        }

        ByteBuf buffer = Unpooled.buffer();
        new PacketSession().writeTo(buffer, Side.CLIENT);
        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(0, buffer.readableBytes());
        verify(config).updateSession("p0", 0);
        verify(config).updateSession("p255", 255);
        verify(config, never()).updateSession(eq("p256"), anyInt());
        verify(config, times(260)).updateSession(anyString(), anyInt());
    }

    @Test
    public void negativeCountIsIgnored() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);
        buffer.writeInt(-1);
        buffer.writeInt(777);

        new PacketSession().readFrom(buffer, Side.CLIENT);

        assertEquals(4, buffer.readableBytes());
        assertEquals(777, buffer.readInt());
        verify(config).updateSession("shellConstructionPowerRequirement", 11);
        verify(config).updateSession("allowCrossDimensional", 22);
        verify(config).updateSession("overrideDeathIfThereAreAvailableShells", 33);
        verify(config).updateSession("hardMode", 44);
        verify(config, times(4)).updateSession(anyString(), anyInt());
    }

    @Test
    public void serverSideDecodeAcceptsLegacyFourIntPayload() {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(11);
        buffer.writeInt(22);
        buffer.writeInt(33);
        buffer.writeInt(44);

        new PacketSession().readFrom(buffer, Side.SERVER);

        assertEquals(0, buffer.readableBytes());
        verify(config, never()).updateSession(anyString(), anyInt());
    }
}
