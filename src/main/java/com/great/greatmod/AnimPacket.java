package com.great.greatmod;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Servidor -> clientes: "este jugador esta haciendo la animacion X durante N ticks". */
public class AnimPacket {
    public final UUID id;
    public final int anim, dur;

    public AnimPacket(UUID id, int anim, int dur) { this.id = id; this.anim = anim; this.dur = dur; }

    public static void encode(AnimPacket m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeByte(m.anim); b.writeShort(m.dur); }

    public static AnimPacket decode(FriendlyByteBuf b) { return new AnimPacket(b.readUUID(), b.readByte(), b.readShort()); }

    public static void handle(AnimPacket m, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientAnim.start(m.id, m.anim, m.dur)));
        c.setPacketHandled(true);
    }
}
