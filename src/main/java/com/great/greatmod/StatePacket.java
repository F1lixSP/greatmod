package com.great.greatmod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Servidor -> clientes: avisa del estado visual de un jugador. */
public class StatePacket {
    public final UUID id;
    public final int state;

    public StatePacket(UUID id, int state) { this.id = id; this.state = state; }

    public static void encode(StatePacket m, FriendlyByteBuf buf) { buf.writeUUID(m.id); buf.writeByte(m.state); }

    public static StatePacket decode(FriendlyByteBuf buf) { return new StatePacket(buf.readUUID(), buf.readByte()); }

    public static void handle(StatePacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> ClientState.set(m.id, m.state));
        c.setPacketHandled(true);
    }
}
