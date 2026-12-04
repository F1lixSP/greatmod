package com.great.greatmod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ActionPacket {
    public final int id;
    public final boolean alt;   // ALT mantenido: usa la version contraria (normal <-> Burner)

    public ActionPacket(int id, boolean alt) { this.id = id; this.alt = alt; }

    public static void encode(ActionPacket m, FriendlyByteBuf buf) { buf.writeByte(m.id | (m.alt ? 64 : 0)); }

    public static ActionPacket decode(FriendlyByteBuf buf) {
        int b = buf.readByte();
        return new ActionPacket(b & 63, (b & 64) != 0);
    }

    public static void handle(ActionPacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer p = c.getSender();
            if (p != null && m.id >= 0 && m.id <= Abilities.GUARD) {
                Abilities.handle(p, m.id, m.alt);
            }
        });
        c.setPacketHandled(true);
    }
}
