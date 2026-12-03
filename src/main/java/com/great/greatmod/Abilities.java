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
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Niveles (tier):
 *   0 = normal | 1 = Great (mejora buena) | 2 = Ojo Rojo (mejora extrema) | 3 = Fusion Lohumlagha (intocable)
 * Ojo Rojo y Fusion son excluyentes (activar uno apaga el otro) y SOLO se activan con su tecla.
 */
public class Abilities {
    public static final String ACTIVE = "great_active";
    public static final String RED = "great_red";
    public static final String FUSION = "great_fusion";
    public static final String BLESSED = "great_blessed";
    public static final String[] ALL_KEYS = { ACTIVE, RED, FUSION, BLESSED };

    public static final int TRANSFORM = 0, RED_EYE = 1, FUSION_ID = 2, SWORD = 3, PUNCH = 4,
            CLEAVE = 5, AURA = 6, UNCUT = 7, BEAR = 8, BEHEAD = 9, DASH = 10;

    static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.04f, 0.0f, 0.06f), 2.0f);
    static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(0.85f, 0.0f, 0.0f), 1.6f);
    static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.6f, 0.3f, 1.0f), 1.6f);

    private static final UUID HP_MOD = UUID.fromString("5f1b6b2e-3c0d-4a7e-9a3e-6d1f2f0f7a11");
    private static final Map<UUID, long[]> CD = new HashMap<>();

    // =====================================================================
    //  Estado y niveles
    // =====================================================================
    public static boolean is(Player p, String k) { return p.getPersistentData().getBoolean(k); }
    public static void set(Player p, String k, boolean v) { p.getPersistentData().putBoolean(k, v); }
    public static boolean active(Player p) { return is(p, ACTIVE); }

    public static int tier(Player p) {
        if (!active(p)) return 0;
        if (is(p, FUSION)) return 3;
        if (is(p, RED)) return 2;
        return 1;
    }

    /** Multiplicador de dano de las habilidades: x1 / x2 / x10 (sin bendicion la Fusion rinde a la mitad: x5). */
    public static double dmg(Player p) {
        switch (tier(p)) {
            case 2: return 2.0;
            case 3: return is(p, BLESSED) ? 10.0 : 5.0;
            default: return 1.0;
        }
    }

    /** Multiplicador de alcance lineal: x1 / x3 / x6 (5 -> 15 -> 30 bloques en el punetazo). */
    public static double reach(Player p) {
        switch (tier(p)) {
            case 2: return 3.0;
            case 3: return is(p, BLESSED) ? 6.0 : 3.0;
            default: return 1.0;
        }
    }

    /** Multiplicador de area: x1 / x2 / x4. */
    public static double area(Player p) {
        switch (tier(p)) {
            case 2: return 2.0;
            case 3: return is(p, BLESSED) ? 4.0 : 2.0;
            default: return 1.0;
        }
    }

    static void msg(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    public static void sync(ServerPlayer p) {
        if (Net.CHANNEL == null) return;
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new StatePacket(p.getUUID(), tier(p)));
    }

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
        if (!is(p, BLESSED)) { msg(p, "§cBear aun no te considera digno. Derrota al Ender Dragon o al Wither."); return false; }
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
    //  Transformaciones (todas manuales)
    // =====================================================================
    private static void toggleGreat(ServerPlayer p) {
        boolean on = !active(p);
        set(p, ACTIVE, on);
        clearEffects(p);
        ServerLevel l = (ServerLevel) p.level();
        if (on) {
            msg(p, "§4§lGREAT §r§7- el poder despierta");
            l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1f, 0.7f);
            l.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 3, 0.5, 0.5, 0.5, 0);
        } else {
            set(p, RED, false);
            set(p, FUSION, false);
            dismiss(p);
            msg(p, "§7Has vuelto a la normalidad");
        }
        syncHealthMod(p);
        sync(p);
    }

    public static void setRed(ServerPlayer p, boolean on) {
        set(p, RED, on);
        if (on) set(p, FUSION, false);
        clearEffects(p);
        syncHealthMod(p);
        msg(p, on ? "§4§lOJO ROJO §r§c- intencion asesina desatada" : "§7Ojo Rojo desactivado");
        if (on) p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1f, 0.6f);
        sync(p);
    }

    private static void setFusion(ServerPlayer p, boolean on) {
        set(p, FUSION, on);
        if (on) set(p, RED, false);
        clearEffects(p);
        syncHealthMod(p);
        if (on) {
            msg(p, is(p, BLESSED) ? "§5§lFUSION LOHUMLAGHA §r§d- intocable, salida cosmica completa"
                                  : "§5§lFUSION LOHUMLAGHA §r§7- intocable, pero Bear aun te evalua (poder a la mitad)");
            p.level().playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8f, 1.2f);
        } else msg(p, "§7Fusion desactivada");
        sync(p);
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
            MobEffects.DAMAGE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.FIRE_RESISTANCE };

    // indice = tier - 1
    private static final int[] STR = { 2, 9, 19 };
    private static final int[] HASTE = { 2, 5, 9 };
    private static final int[] SPEED = { 1, 3, 4 };
    private static final int[] JUMP = { 1, 3, 4 };
    private static final int[] RES = { 1, 3, 4 };

    static void clearEffects(ServerPlayer p) { for (MobEffect e : OWN_EFFECTS) p.removeEffect(e); }

    /** Solo vuelve a aplicar el efecto si falta o esta por acabarse (evita refrescos constantes). */
    private static void ensure(ServerPlayer p, MobEffect e, int amp) {
        MobEffectInstance cur = p.getEffect(e);
        if (cur == null || cur.getAmplifier() != amp || cur.getDuration() <= 15) {
            p.addEffect(new MobEffectInstance(e, 40, amp, true, false, false));
        }
    }

    /** +40 de vida maxima en Fusion mediante un modificador permanente (en vez del efecto Health Boost). */
    static void syncHealthMod(ServerPlayer p) {
        AttributeInstance a = p.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) return;
        boolean want = tier(p) == 3;
        AttributeModifier cur = a.getModifier(HP_MOD);
        if (want && cur == null) {
            a.addPermanentModifier(new AttributeModifier(HP_MOD, "great_fusion_hp", 40.0, AttributeModifier.Operation.ADDITION));
            p.setHealth(p.getMaxHealth());
        } else if (!want && cur != null) {
            a.removeModifier(HP_MOD);
            if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        }
    }

    public static void tick(ServerPlayer p) {
        int t = tier(p);
        if (t == 0) return;
        ServerLevel l = (ServerLevel) p.level();
        p.setAirSupply(p.getMaxAirSupply());
        p.clearFire();

        if (p.tickCount % 5 == 0) {
            int i = t - 1;
            ensure(p, MobEffects.DAMAGE_BOOST, STR[i]);
            ensure(p, MobEffects.DIG_SPEED, HASTE[i]);
            ensure(p, MobEffects.MOVEMENT_SPEED, SPEED[i]);
            ensure(p, MobEffects.JUMP, JUMP[i]);
            ensure(p, MobEffects.DAMAGE_RESISTANCE, RES[i]);
            ensure(p, MobEffects.WATER_BREATHING, 0);
            ensure(p, MobEffects.FIRE_RESISTANCE, 0);
            if (t >= 2) {
                for (MobEffectInstance inst : new ArrayList<>(p.getActiveEffects())) {
                    if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(inst.getEffect());
                }
            }
            if (p.getFoodData().getFoodLevel() < 20) p.getFoodData().setFoodLevel(20);
        }
        if (p.tickCount % 20 == 0) syncHealthMod(p);

        if (t == 3) {
            if (p.getHealth() < p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        } else if (is(p, BLESSED) && p.tickCount % 20 == 0 && p.getHealth() < p.getMaxHealth()) {
            p.heal(4.0f);
        }

        // Auras visibles
        if (p.tickCount % 2 == 0) {
            double x = p.getX(), y = p.getY(), z = p.getZ();
            if (t == 1) {
                l.sendParticles(ParticleTypes.SMOKE, x, y + 0.2, z, 1, 0.3, 0.1, 0.3, 0.01);
            } else if (t == 2) {
                l.sendParticles(RED_DUST, x, y + 1.0, z, 5, 0.45, 0.9, 0.45, 0);
                l.sendParticles(ParticleTypes.FLAME, x, y + 0.1, z, 2, 0.3, 0.05, 0.3, 0.02);
            } else {
                l.sendParticles(VIOLET, x, y + 1.0, z, 6, 0.5, 1.0, 0.5, 0);
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.5, z, 4, 0.4, 0.7, 0.4, 0.03);
                l.sendParticles(ParticleTypes.END_ROD, x, y + 1.0, z, 1, 0.6, 1.0, 0.6, 0.01);
            }
        }
    }

    /** Fusion: lo rescata del vacio (nada puede danarlo). */
    public static void rescueFromVoid(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        BlockPos sp = l.getSharedSpawnPos();
        p.teleportTo(l, sp.getX() + 0.5, sp.getY() + 1, sp.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.fallDistance = 0;
    }

    /** Impacto contra el suelo tras una caida larga. */
    public static void slam(ServerPlayer p, float dist) {
        ServerLevel l = (ServerLevel) p.level();
        int t = tier(p);
        double r = Math.min(10.0, (1.5 + dist / 5.0) * Math.sqrt(area(p)));
        for (Entity e : targets(l, p, p.getBoundingBox().inflate(r * 2, 3, r * 2))) {
            hit(l, p, e, (float) (12 * dmg(p)));
            knock(e, e.position().subtract(p.position()), 1.5 + 0.3 * t, 0.6);
        }
        BlockPos c = p.blockPosition().below();
        int ri = (int) Math.ceil(r);
        float maxH = t == 1 ? 5.0f : Float.MAX_VALUE;
        for (int dx = -ri; dx <= ri; dx++)
            for (int dy = -ri; dy <= 0; dy++)
                for (int dz = -ri; dz <= ri; dz++)
                    if (dx * dx + dy * dy + dz * dz <= r * r) cut(l, c.offset(dx, dy, dz), maxH);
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
    //  Tecnicas (todas escalan con el nivel: dmg / reach / area)
    // =====================================================================

    /** Punetazo de presion de aire: 5 bloques -> 15 (Ojo Rojo, dano x2) -> 30 (Fusion, dano x10). */
    private static void punch(ServerPlayer p, ServerLevel l) {
        if (cd(p, PUNCH, 8)) return;
        int t = tier(p);
        double range = 5 * reach(p), width = 1.2 + t * 0.8, dm = dmg(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(width + 1);
        for (Entity e : targets(l, p, box)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along < 0 || along > range) continue;
            double perp = to.subtract(look.scale(along)).length();
            if (perp > width + e.getBbWidth() / 2) continue;
            hit(l, p, e, (float) (15 * dm));
            knock(e, look, 1.5 + t, 0.4 + 0.1 * t);
        }
        if (t >= 2) {   // la onda rompe bloques blandos (hojas, cristal, tierra...)
            int r = t == 3 ? 1 : 0;
            float maxH = t == 3 ? 3.0f : 1.0f;
            for (double i = 2; i <= range; i += 1.0) {
                Vec3 c = eye.add(look.scale(i));
                for (int dx = -r; dx <= r; dx++)
                    for (int dy = -r; dy <= r; dy++)
                        for (int dz = -r; dz <= r; dz++)
                            cut(l, BlockPos.containing(c.add(dx, dy, dz)), maxH);
            }
        }
        double step = Math.max(1.0, range / 15.0);
        for (double i = 1; i <= range; i += step) {
            Vec3 c = eye.add(look.scale(i));
            l.sendParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 3 + t * 2, width * 0.5, width * 0.5, width * 0.5, 0.05);
            if (t >= 2) l.sendParticles(t == 3 ? VIOLET : RED_DUST, c.x, c.y, c.z, 2, width * 0.4, width * 0.4, width * 0.4, 0);
            l.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5f, 1.4f - 0.2f * t);
    }

    /** "Five Steps Back": arco de 180 -> 240 -> 360 grados, radio 5 -> 10 -> 20. */
    private static void cleave(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, CLEAVE, 20)) return;
        int t = tier(p);
        double range = 5 * area(p), dm = dmg(p);
        double minDot = t == 1 ? 0.0 : (t == 2 ? -0.5 : -2.0);
        Vec3 h = flat(p);
        for (Entity e : targets(l, p, p.getBoundingBox().inflate(range, 3 + t, range))) {
            Vec3 to = e.position().subtract(p.position());
            Vec3 f = new Vec3(to.x, 0, to.z);
            double d = f.length();
            if (d > range + e.getBbWidth()) continue;
            if (d > 0.01 && f.normalize().dot(h) < minDot) continue;
            hit(l, p, e, (float) (20 * dm));
            knock(e, f, 2.4 + 0.3 * t, 0.35 + 0.1 * t);
        }
        int half = t == 1 ? 90 : (t == 2 ? 120 : 180);
        double rs = Math.max(1.5, range / 8.0);
        for (int a = -half; a <= half; a += 15) {
            Vec3 dir = rot(h, Math.toRadians(a));
            for (double r = 2; r <= range; r += rs) {
                Vec3 c = p.position().add(0, 1.2, 0).add(dir.scale(r));
                l.sendParticles(t == 3 ? VIOLET : (t == 2 ? RED_DUST : BLACK), c.x, c.y, c.z, 1, 0.1, 0.2, 0.1, 0);
                if (r + rs > range) l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2f, 0.5f);
    }

    /** Aura de espada: largo 10 -> 30 -> 60, ancho creciente. Destruye proyectiles. */
    private static void aura(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, AURA, 15)) return;
        int t = tier(p);
        double len = 10 * reach(p), half = 3 * area(p), dm = dmg(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), fh = flat(p);
        Vec3 right = new Vec3(-fh.z, 0, fh.x);
        int n = 24;
        double step = len / n;
        Set<Entity> done = new HashSet<>();
        for (int s = 1; s <= n; s++) {
            double i = Math.max(2.0, s * step);
            Vec3 c = eye.add(look.scale(i));
            double js = Math.max(1.0, half / 4.0);
            for (double j = -half; j <= half; j += js) {
                Vec3 pt = c.add(right.scale(j)).add(0, -Math.abs(j) * 0.12, 0);
                l.sendParticles(t == 3 ? VIOLET : (t == 2 ? RED_DUST : BLACK), pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
            }
            AABB b = new AABB(c, c).inflate(step / 2 + half * 0.6, 2.5 * Math.sqrt(area(p)), step / 2 + half * 0.6);
            for (Entity e : targets(l, p, b)) if (done.add(e)) hit(l, p, e, (float) (20 * dm));
            for (Projectile pr : l.getEntitiesOfClass(Projectile.class, b)) {
                if (pr.getOwner() != p) pr.discard();
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1f, 1.5f);
    }

    /** Corte Incortable: largo 8 -> 24 -> 48. Normal: corta piedra/minerales; Ojo Rojo y Fusion: todo (menos bedrock) y mata. */
    private static void uncuttable(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, UNCUT, 30)) return;
        int t = tier(p);
        double len = 8 * reach(p);
        int halfW = (int) Math.ceil(1 + area(p));
        int halfH = t;
        float maxH = t == 1 ? 5.0f : Float.MAX_VALUE;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(len));
        Vec3 fh = flat(p), right = new Vec3(-fh.z, 0, fh.x);
        DamageSource kill = cosmic(l, p);
        for (Entity e : targets(l, p, new AABB(eye, end).inflate(3 + t))) {
            AABB bb = e.getBoundingBox().inflate(1.5 + t * 0.5);
            if (bb.contains(eye) || bb.clip(eye, end).isPresent()) {
                if (t == 1) hit(l, p, e, (float) (60 * dmg(p))); else e.hurt(kill, 100000f);
            }
        }
        for (int i = 1; i <= (int) len; i++) {
            Vec3 c = eye.add(look.scale(i));
            for (int j = -halfW; j <= halfW; j++)
                for (int k = -halfH; k <= halfH; k++)
                    cut(l, BlockPos.containing(c.add(right.scale(j)).add(0, k, 0)), maxH);
            l.sendParticles(t == 3 ? VIOLET : RED_DUST, c.x, c.y, c.z, 3, 0.3, 0.3, 0.3, 0);
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_HURT, SoundSource.PLAYERS, 1.5f, 0.5f);
    }

    /** Bear Garbs: zanja de 40 -> 64 -> 96 bloques y mas ancha. Requiere bendicion de Bear. */
    private static void bearGarbs(ServerPlayer p, ServerLevel l) {
        if (!needBless(p) || !needSword(p) || cd(p, BEAR, 200)) return;
        int t = tier(p);
        int len = t == 3 ? 96 : (t == 2 ? 64 : 40);
        int halfW = t;
        Vec3 h = flat(p), right = new Vec3(-h.z, 0, h.x), o = p.position();
        DamageSource src = cosmic(l, p);
        AABB zone = new AABB(o, o.add(h.scale(len))).inflate(8 + 4 * t, 40, 8 + 4 * t);
        for (Entity e : targets(l, p, zone)) e.hurt(src, 100000f);
        int by = (int) Math.floor(o.y);
        for (int i = 1; i <= len; i++) {
            Vec3 c = o.add(h.scale(i));
            for (int j = -halfW; j <= halfW; j++) {
                BlockPos b = BlockPos.containing(c.add(right.scale(j)));
                for (int y = by - 16; y <= by + 8; y++) cut(l, new BlockPos(b.getX(), y, b.getZ()), Float.MAX_VALUE);
            }
            if (i % 2 == 0) {
                for (int y = -16; y <= 64; y += 6)
                    l.sendParticles(ParticleTypes.END_ROD, c.x, o.y + y, c.z, 2, 0.1, 0.1, 0.1, 0.02);
            }
            if (i % 20 == 10) lightning(l, c);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3f, 0.4f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3f, 0.5f);
        msg(p, "§6§lCheonhayangdan: BEAR GARBS");
    }

    /** Decapitacion cosmica: alcance 16 -> 48 -> 96. En Ojo Rojo/Fusion ademas hay onda de choque al llegar. */
    private static void behead(ServerPlayer p, ServerLevel l) {
        if (!needBless(p) || !needSword(p)) return;
        int t = tier(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double range = 16 * reach(p), bestDot = 0.93;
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
        if (t >= 2) {
            double r = 3 * area(p);
            for (Entity e : targets(l, p, new AABB(c, c).inflate(r))) {
                if (e != best) hit(l, p, e, (float) (40 * dmg(p)));
            }
        }
        l.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 6, 0.6, 0.6, 0.6, 0);
        l.sendParticles(RED_DUST, c.x, c.y, c.z, 30, 0.6, 0.8, 0.6, 0);
        lightning(l, c);
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 2f, 0.4f);
    }

    /** Propulsion: velocidad 1.2 -> 2.2 -> 3.5. Agachado = frenar en seco. */
    private static void dash(ServerPlayer p, ServerLevel l) {
        if (cd(p, DASH, 3)) return;
        p.fallDistance = 0;
        if (p.isShiftKeyDown()) {
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            return;
        }
        int t = tier(p);
        double s = t == 1 ? 1.2 : (t == 2 ? 2.2 : 3.5);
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

    static void cut(ServerLevel l, BlockPos pos, float maxHardness) {
        BlockState s = l.getBlockState(pos);
        if (s.isAir()) return;
        float h = s.getDestroySpeed(l, pos);
        if (h < 0 || h > maxHardness) return;   // no toca bedrock/barrier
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
