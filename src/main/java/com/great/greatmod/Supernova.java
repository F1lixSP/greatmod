package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * La Estrella del Supernova: una estrella en las manos de Great (entidades display reales + particulas)
 * que concentra su determinacion y se lanza hacia adelante como un rayo arcoiris que aniquila todo.
 */
final class Supernova {
    private static final Set<UUID> BUSY = new HashSet<>();
    private static final Map<UUID, Entity[]> STARS = new HashMap<>();   // [0] = estrella principal, [1..4] = satelites de colores
    private static final int CHARGE = 64;

    private static final String MAIN = "{id:\"minecraft:nether_star\",Count:1b}";
    private static final String[] SAT = {
            "{id:\"minecraft:firework_star\",Count:1b,tag:{Explosion:{Colors:[I;16711680]}}}",
            "{id:\"minecraft:firework_star\",Count:1b,tag:{Explosion:{Colors:[I;16763904]}}}",
            "{id:\"minecraft:firework_star\",Count:1b,tag:{Explosion:{Colors:[I;3368703]}}}",
            "{id:\"minecraft:firework_star\",Count:1b,tag:{Explosion:{Colors:[I;3407667]}}}" };
    private static final String[] LAYERS = {
            "minecraft:red_stained_glass", "minecraft:orange_stained_glass", "minecraft:yellow_stained_glass",
            "minecraft:lime_stained_glass", "minecraft:light_blue_stained_glass", "minecraft:purple_stained_glass",
            "minecraft:white_concrete" };
    private static final double[] LF = { 1.0, 0.86, 0.72, 0.58, 0.44, 0.30, 0.16 };

    private static Vec3 starPos(ServerPlayer p) {
        return p.getEyePosition().add(p.getLookAngle().scale(1.7)).add(0, -0.5, 0);
    }

    static void start(ServerPlayer p, ServerLevel l) {
        if (BUSY.contains(p.getUUID())) return;
        int t = Abilities.tier(p);
        int cdTicks = t == 3 ? 600 : (t == 2 ? 900 : 1200);
        if (Abilities.cd(p, Abilities.SUPERNOVA, cdTicks + CHARGE + 60)) return;
        BUSY.add(p.getUUID());
        Abilities.anim(p, Abilities.A_CHARGE, CHARGE + 4);
        Abilities.msg(p, "§b§lETAPA DE ACTIVACIÓN UNO");
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2f, 0.8f);

        // estrella real (entidades display) frente a las manos
        Vec3 c = starPos(p);
        Entity[] st = new Entity[5];
        st[0] = Fx.spawn(l, EntityType.ITEM_DISPLAY, Fx.itemSnbt(MAIN, c, 0.4, 0, 3));
        for (int i = 0; i < 4; i++) st[i + 1] = Fx.spawn(l, EntityType.ITEM_DISPLAY, Fx.itemSnbt(SAT[i], c, 0.5, 0, 3));
        STARS.put(p.getUUID(), st);

        for (int k = 0; k < CHARGE; k++) {
            final int kk = k;
            Scheduler.later(k + 1, () -> charge(p, kk));
        }
        Scheduler.later(CHARGE + 2, () -> release(p));
    }

    private static void clearStars(ServerPlayer p) {
        Entity[] st = STARS.remove(p.getUUID());
        if (st == null) return;
        for (Entity e : st) if (e != null && !e.isRemoved()) e.discard();
    }

    private static void charge(ServerPlayer p, int k) {
        if (!Abilities.valid(p)) { BUSY.remove(p.getUUID()); clearStars(p); return; }
        ServerLevel l = (ServerLevel) p.level();
        p.setDeltaMovement(Vec3.ZERO);   // flota en su sitio mientras concentra su poder
        p.hurtMarked = true;
        p.fallDistance = 0;
        int t = Abilities.tier(p);
        Vec3 look = p.getLookAngle(), fh = Abilities.flat(p);
        Vec3 u = new Vec3(-fh.z, 0, fh.x);
        Vec3 v = look.cross(u).normalize();
        if (v.y < 0) v = v.scale(-1);
        Vec3 c = starPos(p);
        double prog = k / (double) CHARGE;
        double fac = 1 + 0.3 * (t - 1);
        double sc = (0.25 + 1.3 * prog) * fac;
        double rot = k * 0.13;

        // ---- estrella real (display)
        Entity[] st = STARS.get(p.getUUID());
        if (st != null) {
            if (st[0] != null) {
                st[0].setPos(c.x, c.y, c.z);
                if (k % 3 == 0) Fx.update(st[0], Fx.itemSnbt(MAIN, c, (0.5 + 3.0 * prog) * fac, rot, 4));
            }
            for (int i = 0; i < 4; i++) {
                if (st[i + 1] == null) continue;
                double a = k * 0.22 + i * Math.PI / 2;
                Vec3 sp = c.add(u.scale(Math.cos(a) * sc * 1.7)).add(v.scale(Math.sin(a) * sc * 1.7));
                st[i + 1].setPos(sp.x, sp.y, sp.z);
                if (k % 4 == 0) Fx.update(st[i + 1], Fx.itemSnbt(SAT[i], sp, (0.4 + 0.5 * prog) * fac, -rot * 2, 5));
            }
        }

        // ---- particulas (forzadas) que acompanan
        Fx.astroid(l, Fx.dust(0.4f, 1f, 1f, 1.5f), c, u, v, sc, rot, 30);
        Fx.astroid(l, ParticleTypes.END_ROD, c, u, v, sc * 0.55, -rot * 1.3 + Math.PI / 4, 16);
        float[][] cols = { { 1f, 0.9f, 0.1f }, { 0.2f, 0.4f, 1f }, { 1f, 0.2f, 0.2f }, { 0.2f, 1f, 0.3f } };
        for (int i = 0; i < 4; i++) {
            double a = k * 0.22 + i * Math.PI / 2;
            Vec3 sp = c.add(u.scale(Math.cos(a) * sc * 1.7)).add(v.scale(Math.sin(a) * sc * 1.7));
            Fx.astroid(l, Fx.dust(cols[i][0], cols[i][1], cols[i][2], 1.4f), sp, u, v, 0.2 + 0.15 * prog, rot * 2, 10);
        }
        if (k % 2 == 0) Fx.ring(l, Fx.rainbow(k * 0.04, 1.4f), c, look, sc * 1.25, 22, 0);
        for (int i = 0; i < 4; i++) {   // energia que converge
            double a = l.random.nextDouble() * Math.PI * 2, b = l.random.nextDouble() * Math.PI - Math.PI / 2;
            Vec3 off = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)).scale(3.5);
            Fx.vel(l, ParticleTypes.END_ROD, c.add(off), off.scale(-1), 0.12);
        }
        if (k % 8 == 0) {
            l.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 2f, 0.5f + (float) prog * 1.5f);
        }
        if (k == 40) Abilities.msg(p, "§d§lETAPA DE ACTIVACIÓN DOS");
    }

    private static void release(ServerPlayer p) {
        if (!Abilities.valid(p)) { BUSY.remove(p.getUUID()); clearStars(p); return; }
        ServerLevel l = (ServerLevel) p.level();
        int t = Abilities.tier(p);
        Vec3 dir = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(dir.scale(1.5)).add(0, -0.3, 0);
        double len = t == 3 ? 280 : (t == 2 ? 160 : 80);
        double rad = t == 3 ? 8 : (t == 2 ? 5 : 3);
        Vec3 u = Fx.basisU(dir), v = dir.cross(u);
        double yaw = p.getYRot(), pitch = p.getXRot();
        clearStars(p);
        Abilities.anim(p, Abilities.A_RELEASE, 26);
        Abilities.swing(p);
        Abilities.msg(p, "§b§lSUPERNOVA");
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4f, 0.5f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 4f, 0.6f);
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 3f, 1.4f);
        Fx.s(l, ParticleTypes.FLASH, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
        Fx.p(l, ParticleTypes.EXPLOSION_EMITTER, origin, 2, 1.0, 0);

        int speed = 12;   // bloques que avanza el rayo por tick
        int ticks = (int) Math.ceil(len / speed);

        // ---- rayo arcoiris real: cajas de colores concentricas (entidades display) que crecen hacia adelante
        double cull = len * 2 + 20;
        Entity[] beam = new Entity[LAYERS.length];
        for (int i = 0; i < LAYERS.length; i++) {
            double r = rad * LF[i];
            beam[i] = Fx.block(l, LAYERS[i], origin, yaw, pitch, r * 2, r * 2, 0.3, -r, -r, 0, 0, cull);
        }
        Scheduler.later(1, () -> {
            for (int i = 0; i < LAYERS.length; i++) {
                double r = rad * LF[i];
                Fx.update(beam[i], Fx.blockSnbt(LAYERS[i], origin, yaw, pitch, r * 2, r * 2, len, -r, -r, 0, ticks, cull));
            }
        });
        Scheduler.later(ticks + 8, () -> {
            for (int i = 0; i < LAYERS.length; i++) {
                Fx.update(beam[i], Fx.blockSnbt(LAYERS[i], origin, yaw, pitch, 0.02, 0.02, len, -0.01, -0.01, 0, 10, cull));
            }
        });
        Scheduler.later(ticks + 22, () -> { for (Entity e : beam) if (e != null && !e.isRemoved()) e.discard(); });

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
            Fx.s(lv, ParticleTypes.FLASH, end.x, end.y, end.z, 1, 0, 0, 0, 0);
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
                Fx.s(l, ParticleTypes.END_ROD, c.x, c.y, c.z, 3, rad * 0.3, rad * 0.3, rad * 0.3, 0.02);
            }
        }
    }
}
