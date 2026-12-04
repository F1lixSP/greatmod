package com.great.greatmod;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Locale;

/** Utilidades visuales: particulas forzadas y entidades "display" (visibles aunque las particulas esten apagadas). */
public class Fx {

    // ------------------------------------------------------------------ particulas
    /** Envia particulas a todos los jugadores cercanos IGNORANDO el ajuste Particulas (Minimas/Reducidas) del cliente. */
    static <T extends ParticleOptions> void s(ServerLevel l, T o, double x, double y, double z, int count,
                                              double dx, double dy, double dz, double speed) {
        for (ServerPlayer pl : l.players()) {
            if (pl.distanceToSqr(x, y, z) > 16384.0) continue;
            l.sendParticles(pl, o, true, x, y, z, count, dx, dy, dz, speed);
        }
    }

    static Vector3f hsv(double h) {
        h = h - Math.floor(h);
        double f = h * 6 - Math.floor(h * 6);
        int i = ((int) Math.floor(h * 6)) % 6;
        float q = (float) (1 - f), t = (float) f;
        switch (i) {
            case 0: return new Vector3f(1, t, 0);
            case 1: return new Vector3f(q, 1, 0);
            case 2: return new Vector3f(0, 1, t);
            case 3: return new Vector3f(0, q, 1);
            case 4: return new Vector3f(t, 0, 1);
            default: return new Vector3f(1, 0, q);
        }
    }

    static DustParticleOptions dust(float r, float g, float b, float size) {
        return new DustParticleOptions(new Vector3f(r, g, b), size);
    }

    static DustParticleOptions rainbow(double h, float size) {
        return new DustParticleOptions(hsv(h), size);
    }

    static void p(ServerLevel l, ParticleOptions o, Vec3 c, int count, double spread, double speed) {
        s(l, o, c.x, c.y, c.z, count, spread, spread, spread, speed);
    }

    /** Particula con velocidad dirigida (count 0 = el cliente usa dx,dy,dz como direccion). */
    static void vel(ServerLevel l, ParticleOptions o, Vec3 c, Vec3 dir, double speed) {
        s(l, o, c.x, c.y, c.z, 0, dir.x, dir.y, dir.z, speed);
    }

    static Vec3 basisU(Vec3 n) {
        Vec3 ref = Math.abs(n.y) < 0.95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        return n.cross(ref).normalize();
    }

    /** Anillo perpendicular a n. Si speed > 0 las particulas salen disparadas en la direccion de n. */
    static void ring(ServerLevel l, ParticleOptions o, Vec3 c, Vec3 n, double r, int cnt, double speed) {
        Vec3 u = basisU(n), v = n.cross(u);
        for (int k = 0; k < cnt; k++) {
            double a = 2 * Math.PI * k / cnt;
            Vec3 pt = c.add(u.scale(Math.cos(a) * r)).add(v.scale(Math.sin(a) * r));
            if (speed > 0) vel(l, o, pt, n, speed);
            else s(l, o, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    /** Onda expansiva horizontal: las particulas salen disparadas hacia afuera desde el centro. */
    static void radial(ServerLevel l, ParticleOptions o, Vec3 c, int cnt, double speed, double up) {
        for (int k = 0; k < cnt; k++) {
            double a = 2 * Math.PI * k / cnt;
            s(l, o, c.x, c.y, c.z, 0, Math.cos(a), up, Math.sin(a), speed);
        }
    }

    static void line(ServerLevel l, ParticleOptions o, Vec3 a, Vec3 b, int steps) {
        for (int i = 0; i <= steps; i++) {
            Vec3 pt = a.add(b.subtract(a).scale(i / (double) steps));
            s(l, o, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** Estrella de 4 puntas (astroide) en el plano (u,v). */
    static void astroid(ServerLevel l, ParticleOptions o, Vec3 c, Vec3 u, Vec3 v, double scale, double rot, int n) {
        double cr = Math.cos(rot), sr = Math.sin(rot);
        for (int k = 0; k < n; k++) {
            double t = 2 * Math.PI * k / n;
            double x = Math.pow(Math.cos(t), 3), y = Math.pow(Math.sin(t), 3);
            double xr = x * cr - y * sr, yr = x * sr + y * cr;
            Vec3 pt = c.add(u.scale(scale * xr)).add(v.scale(scale * yr));
            s(l, o, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    static void column(ServerLevel l, ParticleOptions o, Vec3 base, double h, double r, int cnt) {
        for (int k = 0; k < cnt; k++) {
            double y = h * k / cnt;
            s(l, o, base.x, base.y + y, base.z, 2, r, 0.1, r, 0.02);
        }
    }

    // ------------------------------------------------------------------ entidades display
    static String n(double v) { return String.format(Locale.ROOT, "%.3f", v); }
    static String f(double v) { return n(v) + "f"; }

    static Entity spawn(ServerLevel l, EntityType<?> type, String snbt) {
        try {
            CompoundTag tag = TagParser.parseTag(snbt);
            Entity e = type.create(l);
            if (e == null) return null;
            e.load(tag);
            l.addFreshEntity(e);
            return e;
        } catch (Exception ex) {
            ex.printStackTrace();
            return null;
        }
    }

    /** Vuelve a cargar los datos (escala, posicion...) de una entidad display ya creada. */
    static void update(Entity e, String snbt) {
        if (e == null || e.isRemoved()) return;
        try { e.load(TagParser.parseTag(snbt)); } catch (Exception ex) { /* se ignora */ }
    }

    static void discardLater(Entity e, int ticks) {
        if (e == null) return;
        Scheduler.later(ticks, () -> { if (!e.isRemoved()) e.discard(); });
    }

    static String blockSnbt(String block, Vec3 pos, double yaw, double pitch,
                            double sx, double sy, double sz, double tx, double ty, double tz,
                            int interp, double cull) {
        return "{Pos:[" + n(pos.x) + "d," + n(pos.y) + "d," + n(pos.z) + "d],Rotation:[" + f(yaw) + "," + f(pitch) + "],"
                + "block_state:{Name:\"" + block + "\"},brightness:{sky:15,block:15},view_range:8.0f,"
                + "width:" + f(cull) + ",height:" + f(cull) + ","
                + "transformation:{left_rotation:[0.0f,0.0f,0.0f,1.0f],right_rotation:[0.0f,0.0f,0.0f,1.0f],"
                + "translation:[" + f(tx) + "," + f(ty) + "," + f(tz) + "],scale:[" + f(sx) + "," + f(sy) + "," + f(sz) + "]},"
                + "interpolation_duration:" + interp + ",start_interpolation:0,Tags:[\"great_fx\"]}";
    }

    static Entity block(ServerLevel l, String block, Vec3 pos, double yaw, double pitch,
                        double sx, double sy, double sz, double tx, double ty, double tz, int interp, double cull) {
        return spawn(l, EntityType.BLOCK_DISPLAY, blockSnbt(block, pos, yaw, pitch, sx, sy, sz, tx, ty, tz, interp, cull));
    }

    /** Item que siempre mira a la camara (para la estrella). itemNbt: p.ej. {id:"minecraft:nether_star",Count:1b} */
    static String itemSnbt(String itemNbt, Vec3 pos, double scale, double spin, int interp) {
        return "{Pos:[" + n(pos.x) + "d," + n(pos.y) + "d," + n(pos.z) + "d],item:" + itemNbt
                + ",item_display:\"fixed\",billboard:\"center\",brightness:{sky:15,block:15},view_range:8.0f,"
                + "width:" + f(scale * 2) + ",height:" + f(scale * 2) + ","
                + "transformation:{left_rotation:[0.0f,0.0f," + f(Math.sin(spin / 2)) + "," + f(Math.cos(spin / 2)) + "],"
                + "right_rotation:[0.0f,0.0f,0.0f,1.0f],translation:[0.0f,0.0f,0.0f],scale:[" + f(scale) + "," + f(scale) + "," + f(scale) + "]},"
                + "interpolation_duration:" + interp + ",start_interpolation:0,Tags:[\"great_fx\"]}";
    }

    /** Columna de fuego azul real (bloque de fuego de almas ampliado) que se apaga sola. */
    static void flame(ServerLevel l, Vec3 base, double w, double h, int ticks) {
        Entity e = block(l, "minecraft:soul_fire", base, 0, 0, w, h, w, -w / 2, 0, -w / 2, 0, Math.max(w, h) * 2);
        discardLater(e, ticks);
        Entity g = block(l, "minecraft:light_blue_stained_glass", base, 0, 0, w * 0.5, h, w * 0.5, -w * 0.25, 0, -w * 0.25, 0, Math.max(w, h) * 2);
        discardLater(g, ticks);
    }
}
