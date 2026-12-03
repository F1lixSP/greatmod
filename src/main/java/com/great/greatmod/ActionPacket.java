package com.great.greatmod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ActionPacket {
    public final int id;

    public ActionPacket(int id) { this.id = id; }

    public static void encode(ActionPacket m, FriendlyByteBuf buf) { buf.writeByte(m.id); }

    public static ActionPacket decode(FriendlyByteBuf buf) { return new ActionPacket(buf.readByte()); }

    public static void handle(ActionPacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer p = c.getSender();
            if (p != null && m.id >= 0 && m.id <= Abilities.SUPERNOVA) {
                Abilities.handle(p, m.id);
            }
        });
        c.setPacketHandled(true);
    }
}
