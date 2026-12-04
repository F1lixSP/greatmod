package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/** Modo Burner: tecnicas de fuego azul. Si no golpean nada, dejan el suelo ardiendo con fuego azul. */
final class Burner {
    static final ParticleOptions BLUE = ParticleTypes.SOUL_FIRE_FLAME;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    static void ignite(Entity e, int sec) {
        if (e instanceof LivingEntity) e.setSecondsOnFire(sec);
    }

    static void groundFire(ServerLevel l, Vec3 c, int life) {
        BlockPos start = BlockPos.containing(c);
        for (int dy = 3; dy >= -6; dy--) {
            BlockPos pos = start.offset(0, dy, 0);
            if (l.getBlockState(pos).isAir() && !l.getBlockState(pos.below()).isAir()) {
                Scheduler.soulFire(l, pos, life);
                return;
            }
        }
    }

    /** Deja una zona ardiendo: fuegos azules reales, llamarada grande y brasas que siguen saliendo un buen rato. */
    static void scorch(ServerLevel l, Vec3 c, double radius, int life, int count) {
        for (int k = 0; k < count; k++) {
            Vec3 off = new Vec3((l.random.nextDouble() - 0.5) * 2 * radius, 0, (l.random.nextDouble() - 0.5) * 2 * radius);
            groundFire(l, c.add(off), life);
        }
        Fx.flame(l, c, 1.6, 2.8, Math.min(life, 80));
        Fx.p(l, BLUE, c.add(0, 0.5, 0), 50, radius * 0.5, 0.12);
        for (int k = 1; k * 6 <= life; k++) {
            Scheduler.later(k * 6, () -> {
                Fx.s(l, BLUE, c.x, c.y + 0.4, c.z, 8, radius * 0.6, 0.4, radius * 0.6, 0.03);
                Fx.s(l, ParticleTypes.FLAME, c.x, c.y + 0.2, c.z, 2, radius * 0.5, 0.2, radius * 0.5, 0.01);
            });
        }
    }

    /** Quema (elimina) bloques inflamables: madera, hojas, lana... */
    private static void burnBlocks(ServerLevel l, Vec3 c, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -r; dy <= r; dy++)
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos pos = BlockPos.containing(c.add(dx, dy, dz));
                    BlockState s = l.getBlockState(pos);
                    if (!s.isAir() && s.isFlammable(l, pos, Direction.UP)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
    }

    // ---------------------------------------------------------------- K: activacion del modo Burner
    static void activate(ServerPlayer p, ServerLevel l) {
        Vec3 c = p.position();
        for (int k = 0; k < 4; k++) {   // 4 pilares de fuego azul alrededor
            double a = Math.PI / 2 * k + Math.PI / 4;
            Fx.flame(l, c.add(Math.cos(a) * 2.2, 0, Math.sin(a) * 2.2), 1.1, 4.0, 40);
        }
        for (int k = 0; k < 3; k++) {   // ondas de fuego que se expanden
            final int kk = k;
            Scheduler.later(k * 4 + 1, () -> {
                if (!p.isAlive()) return;
                ServerLevel lv = (ServerLevel) p.level();
                Vec3 o = p.position().add(0, 0.2, 0);
                Fx.radial(lv, BLUE, o, 36, 0.5 + 0.3 * kk, 0.02);
                Fx.ring(lv, BLUE, o.add(0, 0.3, 0), UP, 2.0 + 1.5 * kk, 28, 0);
                Fx.p(lv, ParticleTypes.FLAME, p.position().add(0, 1, 0), 20, 0.8, 0.1);
            });
        }
        Fx.p(l, BLUE, c.add(0, 1, 0), 120, 0.7, 0.18);
        Fx.column(l, BLUE, c, 6, 0.6, 30);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            groundFire(l, c.add(Math.cos(a) * 3, 0, Math.sin(a) * 3), 100);
        }
        Abilities.lightning(l, c);
        l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 0.5f);
        l.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2f, 0.6f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2f, 1.2f);
    }

    // ---------------------------------------------------------------- Z: Puno de Fuego Azul
    static void punch(ServerPlayer p, ServerLevel l) {
        if (Abilities.cd(p, Abilities.PUNCH, 10)) return;
        Abilities.anim(p, Abilities.A_PUNCH, 14);
        Abilities.swing(p);
        Scheduler.later(5, () -> { if (Abilities.valid(p)) punchGo(p, (ServerLevel) p.level()); });
    }

    private static void punchGo(ServerPlayer p, ServerLevel l) {
        int t = Abilities.tier(p);
        double range = 6 * Abilities.reach(p), width = 1.5 + t * 0.7, dm = Abilities.dmg(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(width + 1);
        boolean hitAny = false;
        for (Entity e : Abilities.targets(l, p, box)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along < 0 || along > range) continue;
            double perp = to.subtract(look.scale(along)).length();
            if (perp > width + e.getBbWidth() / 2) continue;
            Abilities.hit(l, p, e, (float) (12 * dm));
            ignite(e, 6 + 4 * t);
            Abilities.knock(e, look, 1.0, 0.3);
            scorch(l, e.position(), 1.5, 80, 3);
            hitAny = true;
        }
        int fires = 0;
        for (double i = 1.5; i <= range; i += 1.0) {
            Vec3 c = eye.add(look.scale(i));
            Fx.s(l, BLUE, c.x, c.y, c.z, 8, width * 0.3, width * 0.3, width * 0.3, 0.03);
            int ii = (int) i;
            if (ii % 3 == 0) Fx.ring(l, ParticleTypes.FLAME, c, look, width * 0.6, 10, 0.4);
            if (fires < 30 && ii % 3 == 0) { groundFire(l, c, 120); fires++; }
        }
        Vec3 end = eye.add(look.scale(range));
        Fx.p(l, ParticleTypes.EXPLOSION, end, 3, 1.5, 0);
        Fx.p(l, BLUE, end, 70, 2.5, 0.15);
        double br = 3 + t * 1.5;
        for (Entity e : Abilities.targets(l, p, new AABB(end, end).inflate(br))) {
            Abilities.hit(l, p, e, (float) (8 * dm));
            ignite(e, 8);
            hitAny = true;
        }
        if (!hitAny) scorch(l, end, 2.5 + t, 200, 10 + 4 * t);   // no toco nada: el suelo queda ardiendo
        l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 0.6f);
        l.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2f, 0.7f);
    }

    // ---------------------------------------------------------------- X: Anillo Infernal
    static void ring(ServerPlayer p, ServerLevel l) {
        if (!Abilities.needSword(p) || Abilities.cd(p, Abilities.CLEAVE, 24)) return;
        Abilities.anim(p, Abilities.A_CLEAVE, 18);
        Abilities.swing(p);
        Scheduler.later(6, () -> { if (Abilities.valid(p)) ringGo(p); });
    }

    private static void ringGo(ServerPlayer p) {
        int t = Abilities.tier(p);
        double R = 6 * Abilities.area(p), dm = Abilities.dmg(p);
        Vec3 o = p.position();
        Set<Entity> done = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            Scheduler.later(k * 3 + 1, () -> {
                if (!Abilities.valid(p)) return;
                ServerLevel lv = (ServerLevel) p.level();
                double r = R * (kk + 1) / 3.0;
                for (Entity e : Abilities.targets(lv, p, new AABB(o, o).inflate(r + 1, 4, r + 1))) {
                    double d = e.position().subtract(o).multiply(1, 0, 1).length();
                    if (d <= r + 1 && d >= r - R / 3.0 - 1 && done.add(e)) {
                        Abilities.hit(lv, p, e, (float) (18 * dm));
                        ignite(e, 8 + 2 * t);
                        e.setDeltaMovement(e.getDeltaMovement().add(0, 0.9, 0));
                        e.hurtMarked = true;
                    }
                }
                int n = Math.max(16, (int) (r * 8));
                for (int j = 0; j < n; j++) {
                    double a = 2 * Math.PI * j / n;
                    Vec3 pt = o.add(Math.cos(a) * r, 0.2, Math.sin(a) * r);
                    Fx.s(lv, BLUE, pt.x, pt.y, pt.z, 2, 0.1, 0.2, 0.1, 0.02);
                    if (j % 3 == 0) Fx.column(lv, BLUE, pt, 3.5, 0.1, 6);
                    if (j % 7 == 0) groundFire(lv, pt, 160);
                    if (j % 12 == 0) Fx.flame(lv, pt, 0.9, 2.6, 25);
                }
                lv.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.5f, 0.5f + 0.2f * kk);
            });
        }
    }

    // ---------------------------------------------------------------- C: Ala de Fuego Azul (media luna que viaja)
    static void wing(ServerPlayer p, ServerLevel l) {
        if (!Abilities.needSword(p) || Abilities.cd(p, Abilities.AURA, 16)) return;
        Abilities.anim(p, Abilities.A_AURA, 16);
        Abilities.swing(p);
        Scheduler.later(5, () -> { if (Abilities.valid(p)) wingGo(p); });
    }

    private static void wingGo(ServerPlayer p) {
        double len = 20 * Abilities.reach(p), half = 3 * Abilities.area(p), dm = Abilities.dmg(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), fh = Abilities.flat(p);
        Vec3 right = new Vec3(-fh.z, 0, fh.x);
        Set<Entity> done = new HashSet<>();
        int steps = (int) Math.max(4, len / 3);
        for (int s = 1; s <= steps; s++) {
            final int ss = s;
            Scheduler.later(ss, () -> {
                if (!Abilities.valid(p)) return;
                ServerLevel lv = (ServerLevel) p.level();
                Vec3 c = eye.add(look.scale(ss * 3.0));
                if (!lv.hasChunkAt(BlockPos.containing(c))) return;
                double js = Math.max(0.6, half / 7);
                for (double j = -half; j <= half; j += js) {
                    double curve = (j * j) / (half * 2.0);
                    Vec3 pt = c.add(right.scale(j)).add(look.scale(-curve));
                    Fx.s(lv, BLUE, pt.x, pt.y, pt.z, 3, 0.1, 0.25, 0.1, 0.01);
                    if (Math.abs(j) > half * 0.6) Fx.s(lv, ParticleTypes.FLAME, pt.x, pt.y, pt.z, 1, 0.1, 0.2, 0.1, 0.01);
                }
                AABB b = new AABB(c, c).inflate(half * 0.7 + 1.5, 2.5, half * 0.7 + 1.5);
                for (Entity e : Abilities.targets(lv, p, b)) {
                    if (done.add(e)) { Abilities.hit(lv, p, e, (float) (14 * dm)); ignite(e, 8); }
                }
                for (Projectile pr : lv.getEntitiesOfClass(Projectile.class, b)) {
                    if (pr.getOwner() != p) pr.discard();
                }
                burnBlocks(lv, c, 1);
                groundFire(lv, c, 80);   // deja un rastro de fuego en el suelo
                if (ss % 4 == 0) Fx.flame(lv, c, 1.2, 2.4, 20);
                if (ss % 3 == 0) lv.playSound(null, BlockPos.containing(c), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.5f, 0.8f);
                if (ss == steps && done.isEmpty()) scorch(lv, c, 3 + half * 0.3, 200, 14);   // no golpeo nada
            });
        }
    }

    // ---------------------------------------------------------------- B: Lanza de Plasma Azul
    static void lance(ServerPlayer p, ServerLevel l) {
        if (!Abilities.needSword(p) || Abilities.cd(p, Abilities.UNCUT, 30)) return;
        Abilities.anim(p, Abilities.A_UNCUT, 16);
        Abilities.swing(p);
        Scheduler.later(6, () -> { if (Abilities.valid(p)) lanceGo(p, (ServerLevel) p.level()); });
    }

    private static void lanceGo(ServerPlayer p, ServerLevel l) {
        int t = Abilities.tier(p);
        double len = 10 * Abilities.reach(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(len));
        DamageSource kill = Abilities.cosmic(l, p);
        boolean hitAny = false;
        for (Entity e : Abilities.targets(l, p, new AABB(eye, end).inflate(2 + t))) {
            AABB bb = e.getBoundingBox().inflate(1.2 + t * 0.4);
            if (bb.contains(eye) || bb.clip(eye, end).isPresent()) {
                if (t == 1) Abilities.hit(l, p, e, (float) (40 * Abilities.dmg(p))); else Abilities.slay(e, kill);
                ignite(e, 15);
                hitAny = true;
            }
        }
        for (int i = 1; i <= (int) len; i++) {
            Vec3 c = eye.add(look.scale(i));
            Fx.s(l, ParticleTypes.END_ROD, c.x, c.y, c.z, 2, 0.05, 0.05, 0.05, 0.01);
            Fx.s(l, BLUE, c.x, c.y, c.z, 4, 0.12, 0.12, 0.12, 0.02);
            Fx.s(l, ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 2, 0.2, 0.2, 0.2, 0.1);
            burnBlocks(l, c, 1);
            if (i % 3 == 0) groundFire(l, c, 100);
            int r = t == 1 ? 0 : 1;
            for (int dx = -r; dx <= r; dx++)
                for (int dy = -r; dy <= r; dy++)
                    for (int dz = -r; dz <= r; dz++)
                        Abilities.cut(l, BlockPos.containing(c.add(dx, dy, dz)), t == 1 ? 1.5f : 5.0f);
        }
        Fx.p(l, BLUE, end, 50, 1.2, 0.12);
        if (!hitAny) scorch(l, end, 3, 200, 12);
        l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 1.4f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1f, 1.6f);
    }

    // ---------------------------------------------------------------- N: Pilares de Sol Azul
    static void pillars(ServerPlayer p, ServerLevel l) {
        if (!Abilities.needBless(p) || !Abilities.needSword(p) || Abilities.cd(p, Abilities.BEAR, 200)) return;
        Abilities.anim(p, Abilities.A_BEAR, 34);
        Abilities.swing(p);
        Abilities.msg(p, "§b§lPilares de Sol Azul");
        Scheduler.later(22, () -> { if (Abilities.valid(p)) pillarsGo(p, (ServerLevel) p.level()); });
    }

    private static void pillarsGo(ServerPlayer p, ServerLevel l) {
        int t = Abilities.tier(p);
        int len = t == 3 ? 96 : (t == 2 ? 64 : 40);
        Vec3 h = Abilities.flat(p), o = p.position();
        DamageSource src = Abilities.cosmic(l, p);
        int n = len / 6;
        for (int k = 1; k <= n; k++) {
            final int kk = k;
            Scheduler.later(kk, () -> {   // una ola de erupciones que se aleja de Great
                if (!Abilities.valid(p)) return;
                ServerLevel lv = (ServerLevel) p.level();
                Vec3 c = o.add(h.scale(kk * 6.0));
                if (!lv.hasChunkAt(BlockPos.containing(c))) return;
                double r = 4 + t;
                for (Entity e : Abilities.targets(lv, p, new AABB(c, c).inflate(r, 40, r))) {
                    Abilities.slay(e, src);
                    ignite(e, 15);
                }
                Fx.column(lv, BLUE, c, 45, 1.6, 40);
                Fx.column(lv, ParticleTypes.FLAME, c, 30, 1.0, 20);
                Fx.ring(lv, BLUE, c.add(0, 0.3, 0), UP, r, 24, 0);
                Fx.flame(lv, c, 3.0, 12.0, 40);   // pilar de fuego azul real
                BlockPos b = BlockPos.containing(c);
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++)
                        for (int dy = -2; dy <= 0; dy++)
                            Abilities.cut(lv, b.offset(dx, dy, dz), 5.0f);
                groundFire(lv, c, 200);
                if (kk % 2 == 0) Abilities.lightning(lv, c);
                lv.playSound(null, b, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3f, 0.5f);
            });
        }
    }

    // ---------------------------------------------------------------- J: Aliento de Fuego
    static void breath(ServerPlayer p, ServerLevel l) {
        if (Abilities.cd(p, Abilities.BLOW, 40)) return;
        Abilities.anim(p, Abilities.A_BLOW, 18);
        Scheduler.later(7, () -> { if (Abilities.valid(p)) breathGo(p, (ServerLevel) p.level()); });
    }

    private static void breathGo(ServerPlayer p, ServerLevel l) {
        int t = Abilities.tier(p);
        double range = 12 * Abilities.reach(p), dm = Abilities.dmg(p);
        double spread = t == 1 ? 0.45 : (t == 2 ? 0.7 : 1.0);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(range * spread + 2);
        boolean hitAny = false;
        for (Entity e : Abilities.targets(l, p, box)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along < 0 || along > range) continue;
            double perp = to.subtract(look.scale(along)).length();
            if (perp > along * spread + 1.5 + e.getBbWidth() / 2) continue;
            Abilities.hit(l, p, e, (float) (6 * dm));
            ignite(e, 10 + 3 * t);
            Abilities.knock(e, look, 1.5 + 0.5 * t, 0.3);
            hitAny = true;
        }
        double step = Math.max(1.5, range / 14.0);
        for (double i = 1.0; i <= range; i += step) {
            Vec3 c = eye.add(look.scale(i));
            double r = 0.5 + i * spread;
            Fx.ring(l, BLUE, c, look, r, Math.min(26, 8 + (int) (r * 2)), 0.9);
            if (t >= 2) Fx.ring(l, ParticleTypes.FLAME, c, look, r * 0.6, 8, 0.7);
        }
        int placed = 0;
        for (double i = 3; i <= Math.min(range, 30) && placed < 25; i += 3) {
            groundFire(l, eye.add(look.scale(i)), 100);
            placed++;
        }
        if (!hitAny) scorch(l, eye.add(look.scale(Math.min(range, 24))), 3, 200, 12);
        l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 3f, 0.5f);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 2f, 0.7f);
    }
}
