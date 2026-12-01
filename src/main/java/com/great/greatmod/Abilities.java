package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Abilities {
    // ---- claves de estado (guardadas en los datos persistentes del jugador) ----
    public static final String ACTIVE = "great_active";
    public static final String RED = "great_red";
    public static final String FUSION = "great_fusion";
    public static final String BLESSED = "great_blessed";
    public static final String[] ALL_KEYS = { ACTIVE, RED, FUSION, BLESSED };

    // ---- ids de acciones (= indice de tecla en ClientEvents.KEYS) ----
    public static final int TRANSFORM = 0, RED_EYE = 1, FUSION_ID = 2, SWORD = 3, PUNCH = 4,
            CLEAVE = 5, AURA = 6, UNCUT = 7, BEAR = 8, BEHEAD = 9, DASH = 10;

    static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.04f, 0.0f, 0.06f), 2.0f);
    static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(0.85f, 0.0f, 0.0f), 1.6f);

    private static final Map<UUID, long[]> CD = new HashMap<>();

    // =====================================================================
    //  Estado
    // =====================================================================
    public static boolean is(Player p, String k) { return p.getPersistentData().getBoolean(k); }
    public static void set(Player p, String k, boolean v) { p.getPersistentData().putBoolean(k, v); }
    public static boolean active(Player p) { return is(p, ACTIVE); }

    /** Multiplicador de poder: Ojo Rojo, Fusion y bendicion de Bear. */
    public static double mult(Player p) {
        boolean b = is(p, BLESSED);
        double m = 1.0;
        if (is(p, RED)) m += 0.5;
        if (is(p, FUSION)) m += b ? 0.75 : 0.25;   // sin bendicion: salida cosmica recortada
        if (b) m *= 1.5;
        return m;
    }

    static void msg(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    private static boolean cd(ServerPlayer p, int id, int ticks) {
        long now = p.level().getGameTime();
        long[] a = CD.computeIfAbsent(p.getUUID(), k -> new long[16]);
        if (now < a[id]) return true;
        a[id] = now + ticks;
        return false;
    }

    static boolean holdsSword(Player p) { return p.getMainHandItem().getItem() instanceof BlackBloodGreatsword; }

    private static boolean needSword(ServerPlayer p) {
        if (!holdsSword(p)) { msg(p, "§cNecesitas la Black Blood Greatsword en la mano (tecla Y)"); return false; }
        return true;
    }

    private static boolean needBless(ServerPlayer p) {
        if (!is(p, BLESSED)) {
            msg(p, "§cBear aun no te considera digno. Derrota al Ender Dragon o al Wither.");
            return false;
        }
        return true;
    }

    // =====================================================================
    //  Despacho
    // =====================================================================
    public static void handle(ServerPlayer p, int id) {
        if (id == TRANSFORM) { toggleGreat(p); return; }
        if (!active(p)) { msg(p, "§cPrimero conviertete en Great (tecla G)"); return; }
        ServerLevel l = (ServerLevel) p.level();
        switch (id) {
            case RED_EYE: setRed(p, !is(p, RED)); break;
            case FUSION_ID: setFusion(p, !is(p, FUSION)); break;
            case SWORD: summon(p); break;
            case PUNCH: punch(p, l); break;
            case CLEAVE: cleave(p, l); break;
            case AURA: aura(p, l); break;
            case UNCUT: uncuttable(p, l); break;
            case BEAR: bearGarbs(p, l); break;
            case BEHEAD: behead(p, l); break;
            case DASH: dash(p, l); break;
            default: break;
        }
    }

    // =====================================================================
    //  Transformaciones
    // =====================================================================
    private static void toggleGreat(ServerPlayer p) {
        boolean on = !active(p);
        set(p, ACTIVE, on);
        clearEffects(p);
        ServerLevel l = (ServerLevel) p.level();
        if (on) {
            msg(p, "§4§lGREAT §r§7- el poder trascendente despierta");
            l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1f, 0.7f);
            l.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 3, 0.5, 0.5, 0.5, 0);
        } else {
            set(p, RED, false);
            set(p, FUSION, false);
            dismiss(p);
            msg(p, "§7Has vuelto a la normalidad");
        }
    }

    public static void setRed(ServerPlayer p, boolean on) {
        set(p, RED, on);
        clearEffects(p);
        msg(p, on ? "§4§lOJO ROJO §r§c- intencion asesina desatada" : "§7Ojo Rojo desactivado");
        if (on) p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1f, 0.6f);
    }

    private static void setFusion(ServerPlayer p, boolean on) {
        set(p, FUSION, on);
        clearEffects(p);
        if (on) {
            msg(p, is(p, BLESSED) ? "§5§lFUSION LOHUMLAGHA §r§d- salida cosmica completa"
                                  : "§5§lFUSION LOHUMLAGHA §r§7- salida cosmica limitada (Bear aun te evalua)");
            p.level().playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8f, 1.2f);
        } else msg(p, "§7Fusion desactivada");
    }

    public static void bless(ServerPlayer p) {
        set(p, BLESSED, true);
        clearEffects(p);
        p.sendSystemMessage(Component.literal("§6§lBear te ha reconocido. §r§eHerencia Cosmica obtenida: vida eterna y poder divino."));
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
    }

    // =====================================================================
    //  Pasivos
    // =====================================================================
    private static final MobEffect[] OWN_EFFECTS = {
            MobEffects.DAMAGE_BOOST, MobEffects.DIG_SPEED, MobEffects.MOVEMENT_SPEED, MobEffects.JUMP,
            MobEffects.DAMAGE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.FIRE_RESISTANCE,
            MobEffects.REGENERATION, MobEffects.HEALTH_BOOST };

    static void clearEffects(ServerPlayer p) { for (MobEffect e : OWN_EFFECTS) p.removeEffect(e); }

    private static void add(ServerPlayer p, MobEffect e, int amp) {
        p.addEffect(new MobEffectInstance(e, 30, amp, true, false, false));
    }

    public static void tick(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        p.setAirSupply(p.getMaxAirSupply());   // "respira" con puro poder
        p.clearFire();

        if (p.tickCount % 5 == 0) {
            boolean red = is(p, RED), fus = is(p, FUSION), bl = is(p, BLESSED);
            add(p, MobEffects.DAMAGE_BOOST, red ? 19 : 9);
            add(p, MobEffects.DIG_SPEED, red ? 9 : 5);
            add(p, MobEffects.MOVEMENT_SPEED, 2 + (red ? 2 : 0) + (fus ? 1 : 0));
            add(p, MobEffects.JUMP, red ? 5 : 3);
            add(p, MobEffects.DAMAGE_RESISTANCE, 4);
            add(p, MobEffects.WATER_BREATHING, 0);
            add(p, MobEffects.FIRE_RESISTANCE, 0);
            if (bl) add(p, MobEffects.REGENERATION, 3);
            if (fus) add(p, MobEffects.HEALTH_BOOST, 9);
            for (MobEffectInstance i : new ArrayList<>(p.getActiveEffects())) {
                if (i.getEffect().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(i.getEffect());
            }
            p.getFoodData().setFoodLevel(20);
        }
        if (p.tickCount % 3 == 0) {
            if (is(p, RED)) l.sendParticles(RED_DUST, p.getX(), p.getY() + 1.7, p.getZ(), 2, 0.25, 0.15, 0.25, 0);
            if (is(p, FUSION)) l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 2, 0.4, 0.8, 0.4, 0.01);
            if (is(p, BLESSED)) l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 1, 0.5, 1, 0.5, 0.01);
        }
    }

    /** Impacto contra el suelo tras una caida larga: onda de choque y crater. */
    public static void slam(ServerPlayer p, float dist) {
        ServerLevel l = (ServerLevel) p.level();
        double m = mult(p);
        double r = Math.min(7.0, 1.5 + dist / 5.0);
        for (Entity e : targets(l, p, p.getBoundingBox().inflate(r * 2, 3, r * 2))) {
            hit(l, p, e, (float) (15 * m));
            knock(e, e.position().subtract(p.position()), 1.5, 0.6);
        }
        BlockPos c = p.blockPosition().below();
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++)
            for (int dy = -ri; dy <= 0; dy++)
                for (int dz = -ri; dz <= ri; dz++)
                    if (dx * dx + dy * dy + dz * dz <= r * r) cut(l, c.offset(dx, dy, dz));
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2f, 0.6f);
    }

    // =====================================================================
    //  Arma
    // =====================================================================
    private static void dismiss(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() instanceof BlackBloodGreatsword) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    private static void summon(ServerPlayer p) {
        if (holdsSword(p)) { dismiss(p); msg(p, "§7Black Blood guardada"); return; }
        dismiss(p);
        Inventory inv = p.getInventory();
        int slot = inv.selected;
        ItemStack old = inv.getItem(slot);
        if (!old.isEmpty()) {
            inv.setItem(slot, ItemStack.EMPTY);
            if (!inv.add(old)) p.drop(old, false);
        }
        inv.setItem(slot, new ItemStack(GreatMod.BLACK_BLOOD.get()));
        msg(p, "§8§lBlack Blood §r§7invocada");
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1f, 0.5f);
    }

    // =====================================================================
    //  Tecnicas
    // =====================================================================
    /** 10. Punetazo de presion de aire. */
    private static void punch(ServerPlayer p, ServerLevel l) {
        if (cd(p, PUNCH, 8)) return;
        double m = mult(p), range = 18;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (Entity e : targets(l, p, p.getBoundingBox().expandTowards(look.scale(range)).inflate(4))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > range || d < 1.0E-4) continue;
            if (to.normalize().dot(look) < 0.85) continue;
            hit(l, p, e, (float) (30 * m));
            knock(e, look, 3.0, 0.5);
        }
        for (int i = 1; i <= range; i += 2) {
            Vec3 c = eye.add(look.scale(i));
            l.sendParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 4, 0.4, 0.4, 0.4, 0.05);
            if (i % 6 == 1) l.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5f, 1.4f);
    }

    /** 11. Tajo ancho "Five Steps Back". */
    private static void cleave(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, CLEAVE, 20)) return;
        double m = mult(p), range = 7 + (is(p, BLESSED) ? 3 : 0);
        Vec3 h = flat(p);
        for (Entity e : targets(l, p, p.getBoundingBox().inflate(range, 3, range))) {
            Vec3 to = e.position().subtract(p.position());
            Vec3 f = new Vec3(to.x, 0, to.z);
            double d = f.length();
            if (d > range + e.getBbWidth()) continue;
            if (d > 0.01 && f.normalize().dot(h) < 0.0) continue;
            hit(l, p, e, (float) (30 * m));
            knock(e, f, 2.4, 0.35);   // empuja ~5+ pasos hacia atras
        }
        for (int a = -90; a <= 90; a += 15) {
            Vec3 dir = rot(h, Math.toRadians(a));
            for (double r = 2; r <= range; r += 1.5) {
                Vec3 c = p.position().add(0, 1.2, 0).add(dir.scale(r));
                l.sendParticles(BLACK, c.x, c.y, c.z, 1, 0.1, 0.2, 0.1, 0);
                if (r + 1.5 > range) l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2f, 0.5f);
    }

    /** 12. Proyeccion de aura de espada (tambien destruye proyectiles/energia). */
    private static void aura(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, AURA, 15)) return;
        double m = mult(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), fh = flat(p);
        Vec3 right = new Vec3(-fh.z, 0, fh.x);
        Set<Entity> done = new HashSet<>();
        for (int i = 2; i <= 32; i++) {
            Vec3 c = eye.add(look.scale(i));
            for (int j = -4; j <= 4; j += 2) {
                Vec3 pt = c.add(right.scale(j * 0.6)).add(0, -Math.abs(j) * 0.12, 0);
                l.sendParticles(BLACK, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
            }
            AABB b = new AABB(c, c).inflate(3.0, 2.5, 3.0);
            for (Entity e : targets(l, p, b)) if (done.add(e)) hit(l, p, e, (float) (25 * m));
            for (Projectile pr : l.getEntitiesOfClass(Projectile.class, b)) {
                if (pr.getOwner() != p) pr.discard();
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1f, 1.5f);
    }

    /** 13. Corte "Incortable": ignora invulnerabilidad y corta bloques (incluso obsidiana). */
    private static void uncuttable(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, UNCUT, 30)) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(24));
        Vec3 fh = flat(p), right = new Vec3(-fh.z, 0, fh.x);
        DamageSource src = cosmic(l, p);
        for (Entity e : targets(l, p, new AABB(eye, end).inflate(3))) {
            AABB bb = e.getBoundingBox().inflate(1.5);
            if (bb.contains(eye) || bb.clip(eye, end).isPresent()) e.hurt(src, 100000f);
        }
        for (int i = 1; i <= 24; i++) {
            Vec3 c = eye.add(look.scale(i));
            for (int j = -2; j <= 2; j++)
                for (int k = -1; k <= 1; k++)
                    cut(l, BlockPos.containing(c.add(right.scale(j)).add(0, k, 0)));
            l.sendParticles(RED_DUST, c.x, c.y, c.z, 3, 0.3, 0.3, 0.3, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_HURT, SoundSource.PLAYERS, 1.5f, 0.5f);
    }

    /** 14. Cheonhayangdan "Bear Garbs": tajo colosal que parte cielo y tierra. Requiere bendicion. */
    private static void bearGarbs(ServerPlayer p, ServerLevel l) {
        if (!needBless(p) || !needSword(p) || cd(p, BEAR, 200)) return;
        Vec3 h = flat(p), right = new Vec3(-h.z, 0, h.x), o = p.position();
        int len = 56;
        DamageSource src = cosmic(l, p);
        AABB zone = new AABB(o, o.add(h.scale(len))).inflate(8, 40, 8);
        for (Entity e : targets(l, p, zone)) e.hurt(src, 100000f);
        int by = (int) Math.floor(o.y);
        for (int i = 1; i <= len; i++) {
            Vec3 c = o.add(h.scale(i));
            for (int j = -1; j <= 1; j++) {
                BlockPos b = BlockPos.containing(c.add(right.scale(j)));
                for (int y = by - 16; y <= by + 8; y++) cut(l, new BlockPos(b.getX(), y, b.getZ()));
            }
            if (i % 2 == 0) {
                for (int y = -16; y <= 64; y += 6)
                    l.sendParticles(ParticleTypes.END_ROD, c.x, o.y + y, c.z, 2, 0.1, 0.1, 0.1, 0.02);
            }
            if (i == 10 || i == 30 || i == 50) lightning(l, c);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3f, 0.4f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3f, 0.5f);
        msg(p, "§6§lCheonhayangdan: BEAR GARBS");
    }

    /** 15. Decapitacion cosmica: salto punto en blanco al objetivo mirado. Requiere bendicion. */
    private static void behead(ServerPlayer p, ServerLevel l) {
        if (!needBless(p) || !needSword(p)) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double range = 48, bestDot = 0.93;
        Entity best = null;
        for (Entity e : targets(l, p, p.getBoundingBox().expandTowards(look.scale(range)).inflate(4))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > range || d < 1.0E-4) continue;
            double dot = to.normalize().dot(look);
            if (dot > bestDot) { bestDot = dot; best = e; }
        }
        if (best == null) { msg(p, "§cSin objetivo a la vista"); return; }
        if (cd(p, BEHEAD, 60)) return;
        Vec3 c = best.getBoundingBox().getCenter(), fh = flat(p);
        double back = Math.max(1.5, best.getBbWidth() + 1.0);
        p.teleportTo(l, c.x - fh.x * back, best.getY(), c.z - fh.z * back, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
        best.hurt(cosmic(l, p), 100000f);
        if (!best.isAlive() || best instanceof EnderDragonPart || best instanceof EnderDragon) {
            ItemStack head = head(best);
            if (!head.isEmpty()) l.addFreshEntity(new ItemEntity(l, c.x, c.y, c.z, head));
        }
        l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 6, 0.6, 0.6, 0.6, 0);
        l.sendParticles(RED_DUST, c.x, c.y, c.z, 30, 0.6, 0.8, 0.6, 0);
        lightning(l, c);
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 2f, 0.4f);
    }

    /** 4. Propulsion de poder: dash en cualquier direccion, en el aire o bajo el agua. Agachado = frenar. */
    private static void dash(ServerPlayer p, ServerLevel l) {
        if (cd(p, DASH, 3)) return;
        p.fallDistance = 0;
        if (p.isShiftKeyDown()) {
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            return;
        }
        double s = 2.2 * (is(p, RED) ? 1.4 : 1.0) * (is(p, FUSION) ? 1.15 : 1.0);
        p.setDeltaMovement(p.getLookAngle().scale(s));
        p.hurtMarked = true;
        l.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
        l.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    // =====================================================================
    //  Utilidades
    // =====================================================================
    static List<Entity> targets(ServerLevel l, ServerPlayer p, AABB box) {
        return l.getEntities(p, box, e ->
                (e instanceof LivingEntity || e instanceof EnderDragonPart) && e.isAlive() && !friendly(l, p, e));
    }

    private static boolean friendly(ServerLevel l, ServerPlayer p, Entity e) {
        if (e instanceof TamableAnimal t && t.isOwnedBy(p)) return true;
        if (e instanceof ServerPlayer && !l.getServer().isPvpAllowed()) return true;
        return false;
    }

    static void hit(ServerLevel l, ServerPlayer p, Entity e, float amount) {
        e.hurt(l.damageSources().playerAttack(p), amount);
    }

    static void knock(Entity e, Vec3 dir, double h, double v) {
        if (!(e instanceof LivingEntity)) return;
        Vec3 d = new Vec3(dir.x, 0, dir.z);
        if (d.lengthSqr() > 1.0E-6) d = d.normalize();
        e.setDeltaMovement(d.x * h, v, d.z * h);
        e.hurtMarked = true;
    }

    /** Dano "cosmico": ignora invulnerabilidad y armadura, pero acredita al jugador. */
    static DamageSource cosmic(ServerLevel l, ServerPlayer p) {
        return new DamageSource(
                l.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.GENERIC_KILL), p);
    }

    static void cut(ServerLevel l, BlockPos pos) {
        BlockState s = l.getBlockState(pos);
        if (s.isAir() || s.getDestroySpeed(l, pos) < 0) return;   // no toca bedrock/barrier
        l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
    }

    private static void lightning(ServerLevel l, Vec3 at) {
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(l);
        if (b == null) return;
        b.moveTo(at.x, at.y, at.z);
        b.setVisualOnly(true);
        l.addFreshEntity(b);
    }

    private static Vec3 flat(ServerPlayer p) { return Vec3.directionFromRotation(0, p.getYRot()); }

    private static Vec3 rot(Vec3 v, double a) {
        double cos = Math.cos(a), sin = Math.sin(a);
        return new Vec3(v.x * cos - v.z * sin, 0, v.x * sin + v.z * cos);
    }

    private static ItemStack head(Entity e) {
        if (e instanceof WitherSkeleton) return new ItemStack(Items.WITHER_SKELETON_SKULL);
        if (e instanceof Skeleton) return new ItemStack(Items.SKELETON_SKULL);
        if (e instanceof Zombie) return new ItemStack(Items.ZOMBIE_HEAD);
        if (e instanceof Creeper) return new ItemStack(Items.CREEPER_HEAD);
        if (e instanceof EnderDragon || e instanceof EnderDragonPart) return new ItemStack(Items.DRAGON_HEAD);
        if (e instanceof ServerPlayer sp) {
            ItemStack s = new ItemStack(Items.PLAYER_HEAD);
            s.getOrCreateTag().putString("SkullOwner", sp.getGameProfile().getName());
            return s;
        }
        return ItemStack.EMPTY;
    }
}
