package com.mrfuzzihead.sync.packet;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.mrfuzzihead.sync.common.Sync;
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
        assertEquals(16, buffer.readableBytes());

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
        assertEquals(16, buffer.readableBytes());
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
}
