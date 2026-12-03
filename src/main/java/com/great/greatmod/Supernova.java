package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * La Estrella del Supernova: una estrella en las manos de Great que concentra su determinacion
 * y se lanza hacia adelante en arcoiris, aniquilando todo en su camino.
 */
final class Supernova {
    private static final Set<UUID> BUSY = new HashSet<>();
    private static final int CHARGE = 64;

    static void start(ServerPlayer p, ServerLevel l) {
        if (BUSY.contains(p.getUUID())) return;
        int t = Abilities.tier(p);
        int cdTicks = t == 3 ? 600 : (t == 2 ? 900 : 1200);
        if (Abilities.cd(p, Abilities.SUPERNOVA, cdTicks + CHARGE + 60)) {
            Abilities.msg(p, "§cLa estrella aun se esta formando (recarga)");
            return;
        }
        BUSY.add(p.getUUID());
        Abilities.anim(p, Abilities.A_CHARGE, CHARGE + 4);
        Abilities.title(p, "§b§lETAPA DE ACTIVACION UNO", "§7La determinacion de Great se concentra...");
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2f, 0.8f);
        for (int k = 0; k < CHARGE; k++) {
            final int kk = k;
            Scheduler.later(k + 1, () -> charge(p, kk));
        }
        Scheduler.later(CHARGE + 2, () -> release(p));
    }

    private static void charge(ServerPlayer p, int k) {
        if (!Abilities.valid(p)) { BUSY.remove(p.getUUID()); return; }
        ServerLevel l = (ServerLevel) p.level();
        p.setDeltaMovement(Vec3.ZERO);   // flota en su sitio mientras concentra su poder
        p.hurtMarked = true;
        p.fallDistance = 0;
        int t = Abilities.tier(p);
        Vec3 look = p.getLookAngle(), fh = Abilities.flat(p);
        Vec3 u = new Vec3(-fh.z, 0, fh.x);
        Vec3 v = look.cross(u).normalize();
        if (v.y < 0) v = v.scale(-1);
        Vec3 c = p.getEyePosition().add(look.scale(1.8)).add(0, -0.45, 0);
        double prog = k / (double) CHARGE;
        double sc = (0.25 + 1.3 * prog) * (1 + 0.3 * (t - 1));
        double rot = k * 0.13;

        Fx.astroid(l, Fx.dust(0.4f, 1f, 1f, 1.3f), c, u, v, sc, rot, 30);                       // estrella principal
        Fx.astroid(l, ParticleTypes.END_ROD, c, u, v, sc * 0.55, -rot * 1.3 + Math.PI / 4, 16);  // nucleo blanco
        float[][] cols = { { 1f, 0.9f, 0.1f }, { 0.2f, 0.4f, 1f }, { 1f, 0.2f, 0.2f }, { 0.2f, 1f, 0.3f } };
        for (int i = 0; i < 4; i++) {                                                            // estrellitas de colores
            double a = k * 0.22 + i * Math.PI / 2;
            Vec3 sp = c.add(u.scale(Math.cos(a) * sc * 1.7)).add(v.scale(Math.sin(a) * sc * 1.7));
            Fx.astroid(l, Fx.dust(cols[i][0], cols[i][1], cols[i][2], 1.2f), sp, u, v, 0.2 + 0.15 * prog, rot * 2, 10);
        }
        if (k % 2 == 0) Fx.ring(l, Fx.rainbow(k * 0.04, 1.2f), c, look, sc * 1.25, 22, 0);
        for (int i = 0; i < 4; i++) {                                                            // energia que converge
            double a = l.random.nextDouble() * Math.PI * 2, b = l.random.nextDouble() * Math.PI - Math.PI / 2;
            Vec3 off = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)).scale(3.5);
            Fx.vel(l, ParticleTypes.END_ROD, c.add(off), off.scale(-1), 0.12);
        }
        if (k % 8 == 0) {
            l.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2f, 0.5f + (float) prog * 1.5f);
        }
        if (k == 40) Abilities.title(p, "§d§lETAPA DE ACTIVACION DOS", "§7Voy a cambiar el mundo.");
    }

    private static void release(ServerPlayer p) {
        if (!Abilities.valid(p)) { BUSY.remove(p.getUUID()); return; }
        ServerLevel l = (ServerLevel) p.level();
        int t = Abilities.tier(p);
        Vec3 dir = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(dir.scale(1.5));
        double len = t == 3 ? 280 : (t == 2 ? 160 : 80);
        double rad = t == 3 ? 8 : (t == 2 ? 5 : 3);
        Vec3 u = Fx.basisU(dir), v = dir.cross(u);
        Abilities.anim(p, Abilities.A_RELEASE, 26);
        Abilities.swing(p);
        Abilities.title(p, "§b§lSUPERNOVA", "§fEse es el final que he elegido para esta historia.");
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4f, 0.5f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4f, 0.6f);
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3f, 1.4f);
        l.sendParticles(ParticleTypes.FLASH, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
        Fx.p(l, ParticleTypes.EXPLOSION_EMITTER, origin, 2, 1.0, 0);

        int speed = 12;   // bloques que avanza el rayo por tick
        int ticks = (int) Math.ceil(len / speed);
        for (int j = 0; j < ticks; j++) {
            final int jj = j;
            Scheduler.later(j + 1, () -> advance(p, origin, dir, u, v, jj * speed, Math.min(len, (jj + 1) * speed), rad, jj));
        }
        Scheduler.later(ticks + 3, () -> {
            BUSY.remove(p.getUUID());
            if (p.isRemoved()) return;
            ServerLevel lv = (ServerLevel) p.level();
            Vec3 end = origin.add(dir.scale(len));
            Fx.p(lv, ParticleTypes.EXPLOSION_EMITTER, end, 4, rad, 0);
            lv.sendParticles(ParticleTypes.FLASH, end.x, end.y, end.z, 1, 0, 0, 0, 0);
        });
    }

    /** Avanza el rayo: mata, borra bloques y dibuja anillos de arcoiris entre d0 y d1. */
    private static void advance(ServerPlayer p, Vec3 o, Vec3 dir, Vec3 u, Vec3 v,
                                double d0, double d1, double rad, int j) {
        if (p.isRemoved()) return;
        ServerLevel l = (ServerLevel) p.level();
        DamageSource src = Abilities.cosmic(l, p);
        Vec3 a = o.add(dir.scale(d0)), b = o.add(dir.scale(d1));
        for (Entity e : Abilities.targets(l, p, new AABB(a, b).inflate(rad + 1))) Abilities.slay(e, src);
        for (double d = d0; d < d1; d += 1.0) {
            Vec3 c = o.add(dir.scale(d));
            if (!l.hasChunkAt(BlockPos.containing(c))) return;
            for (double x = -rad; x <= rad; x += 0.75)
                for (double y = -rad; y <= rad; y += 0.75)
                    if (x * x + y * y <= rad * rad)
                        Abilities.cut(l, BlockPos.containing(c.add(u.scale(x)).add(v.scale(y))), Float.MAX_VALUE);
            if (((int) d) % 2 == 0) {
                Fx.ring(l, Fx.rainbow(d * 0.03 + j * 0.15, 2.0f), c, dir, rad * 0.9, 16, 0);
                l.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 3, rad * 0.3, rad * 0.3, rad * 0.3, 0.02);
            }
        }
    }
}
