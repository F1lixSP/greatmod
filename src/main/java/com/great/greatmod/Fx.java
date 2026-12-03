package com.great.greatmod;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Utilidades de particulas para los efectos visuales. */
public class Fx {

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
        l.sendParticles(o, c.x, c.y, c.z, count, spread, spread, spread, speed);
    }

    /** Particula con velocidad dirigida (count 0 = el cliente usa dx,dy,dz como direccion). */
    static void vel(ServerLevel l, ParticleOptions o, Vec3 c, Vec3 dir, double speed) {
        l.sendParticles(o, c.x, c.y, c.z, 0, dir.x, dir.y, dir.z, speed);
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
            else l.sendParticles(o, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    static void line(ServerLevel l, ParticleOptions o, Vec3 a, Vec3 b, int steps) {
        for (int i = 0; i <= steps; i++) {
            Vec3 pt = a.add(b.subtract(a).scale(i / (double) steps));
            l.sendParticles(o, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0);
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
            l.sendParticles(o, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    static void column(ServerLevel l, ParticleOptions o, Vec3 base, double h, double r, int cnt) {
        for (int k = 0; k < cnt; k++) {
            double y = h * k / cnt;
            l.sendParticles(o, base.x, base.y + y, base.z, 2, r, 0.1, r, 0.02);
        }
    }
}
