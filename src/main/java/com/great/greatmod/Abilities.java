package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Niveles: 0 = normal | 1 = Great | 2 = Ojo Rojo | 3 = Fusion Lohumlagha.
 * Poder: Great x5 (x15 con la espada en mano), Ojo Rojo x30, Fusion x50.
 * Ojo Rojo y Fusion son excluyentes y solo se activan con su tecla. El modo Burner se puede combinar con cualquiera.
 */
public class Abilities {
    public static final String ACTIVE = "great_active";
    public static final String RED = "great_red";
    public static final String FUSION = "great_fusion";
    public static final String BLESSED = "great_blessed";
    public static final String BURNER = "great_burner";
    public static final String[] ALL_KEYS = { ACTIVE, RED, FUSION, BLESSED, BURNER };

    public static final int TRANSFORM = 0, RED_EYE = 1, FUSION_ID = 2, SWORD = 3, PUNCH = 4,
            CLEAVE = 5, AURA = 6, UNCUT = 7, BEAR = 8, BEHEAD = 9, DASH = 10,
            BLOW = 11, BURNER_ID = 12, SUPERNOVA = 13, GUARD = 14;

    // ids de animacion (ver GreatAnim)
    static final int A_PUNCH = 1, A_CLEAVE = 2, A_AURA = 3, A_UNCUT = 4, A_BEAR = 5,
            A_BEHEAD = 6, A_BLOW = 7, A_CHARGE = 8, A_RELEASE = 9, A_GUARD = 10, A_BURNER = 11, A_DASH = 12;

    static final DustParticleOptions BLACK = new DustParticleOptions(new Vector3f(0.04f, 0.0f, 0.06f), 2.0f);
    static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(0.85f, 0.0f, 0.0f), 1.6f);
    static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.6f, 0.3f, 1.0f), 1.6f);

    private static final UUID HP_MOD = UUID.fromString("5f1b6b2e-3c0d-4a7e-9a3e-6d1f2f0f7a11");
    private static final Map<UUID, long[]> CD = new HashMap<>();

    /** true mientras una habilidad inflige dano (para que el multiplicador de golpes no se aplique dos veces). */
    static boolean SKILL_HIT = false;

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

    /** Multiplicador de poder: x5 Great, x15 Great con la espada, x30 Ojo Rojo, x50 Fusion. */
    public static double dmg(Player p) {
        switch (tier(p)) {
            case 3: return 50.0;
            case 2: return 30.0;
            case 1: return holdsSword(p) ? 15.0 : 5.0;
            default: return 1.0;
        }
    }

    /** Alcance lineal: x1 / x3 / x6. */
    public static double reach(Player p) {
        switch (tier(p)) { case 2: return 3.0; case 3: return 6.0; default: return 1.0; }
    }

    /** Area: x1 / x2 / x4. */
    public static double area(Player p) {
        switch (tier(p)) { case 2: return 2.0; case 3: return 4.0; default: return 1.0; }
    }

    /** Valor que se manda a los clientes: bits 0-1 nivel, bit 2 modo Burner. */
    public static int visual(Player p) {
        int t = tier(p);
        return t == 0 ? 0 : (t | (is(p, BURNER) ? 4 : 0) | (guarding(p) ? 8 : 0));
    }

    static void msg(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    static void title(ServerPlayer p, String t, String sub) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(3, 30, 12));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(t)));
    }

    public static void sync(ServerPlayer p) {
        if (Net.CHANNEL == null) return;
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new StatePacket(p.getUUID(), visual(p)));
    }

    static void anim(ServerPlayer p, int id, int dur) {
        if (Net.CHANNEL == null) return;
        Net.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new AnimPacket(p.getUUID(), id, dur));
    }

    static void swing(ServerPlayer p) { p.swing(InteractionHand.MAIN_HAND, true); }

    /** true mientras se usa la version Burner de una tecla (la fija handle()). */
    static boolean BURN_NOW = false;

    private static final String[] NAME = { "Great", "Ojo Rojo", "Fusión", "Espada", "Puñetazo", "Tajo", "Aura de espada",
            "Corte Incortable", "Bear Garbs", "Decapitación", "Propulsión", "Soplido", "Burner", "Supernova", "Guardia" };
    private static final String[] NAME_B = { "", "", "", "", "Puño de Fuego", "Anillo Infernal", "Ala de Fuego",
            "Lanza de Plasma", "Pilares de Sol", "Meteoro Azul", "Propulsión Ígnea", "Aliento de Fuego", "", "", "" };

    /** Devuelve true si la habilidad sigue en recarga. Si no, la arranca y muestra un aviso pequeño en la barra de acción. */
    static boolean cd(ServerPlayer p, int id, int ticks) {
        long now = p.level().getGameTime();
        long[] a = CD.computeIfAbsent(p.getUUID(), k -> new long[16]);
        final String name = (BURN_NOW && !NAME_B[id].isEmpty()) ? "§b" + NAME_B[id] : NAME[id];
        if (now < a[id]) {
            if (a[id] - now >= 5) msg(p, "§c" + name + " §7en recarga: §e" + String.format(Locale.ROOT, "%.1f", (a[id] - now) / 20.0) + "s");
            return true;
        }
        a[id] = now + ticks;
        if (ticks >= 8) msg(p, "§7" + name + " §8» §erecarga " + String.format(Locale.ROOT, "%.1f", ticks / 20.0) + "s");
        if (ticks >= 20) {
            final long until = a[id];
            final UUID uid = p.getUUID();
            Scheduler.later(ticks, () -> {
                long[] b = CD.get(uid);
                if (b != null && b[id] == until && p.isAlive() && !p.isRemoved()) msg(p, "§a✔ " + name + " §alisto");
            });
        }
        return false;
    }

    static boolean valid(ServerPlayer p) { return p.isAlive() && !p.isRemoved() && active(p); }

    static boolean holdsSword(Player p) { return p.getMainHandItem().getItem() instanceof BlackBloodGreatsword; }

    static boolean needSword(ServerPlayer p) {
        if (!holdsSword(p)) { msg(p, "§cNecesitas la Black Blood Greatsword en la mano (tecla Y)"); return false; }
        return true;
    }

    static boolean needBless(ServerPlayer p) {
        if (!is(p, BLESSED)) { msg(p, "§cBear aun no te considera digno. Derrota al Ender Dragon o al Wither."); return false; }
        return true;
    }

    // =====================================================================
    //  Despacho
    // =====================================================================
    /** alt = el jugador mantiene ALT: usa la version contraria (si esta en Burner -> normal, si no -> Burner). */
    public static void handle(ServerPlayer p, int id, boolean alt) {
        if (id == TRANSFORM) { toggleGreat(p); return; }
        if (!active(p)) { msg(p, "§cPrimero conviertete en Great (tecla G)"); return; }
        ServerLevel l = (ServerLevel) p.level();
        boolean b = is(p, BURNER) ^ alt;
        BURN_NOW = b;
        switch (id) {
            case RED_EYE: setRed(p, !is(p, RED)); break;
            case FUSION_ID: setFusion(p, !is(p, FUSION)); break;
            case SWORD: summon(p); break;
            case PUNCH: if (b) Burner.punch(p, l); else punch(p, l); break;
            case CLEAVE: if (b) Burner.ring(p, l); else cleave(p, l); break;
            case AURA: if (b) Burner.wing(p, l); else aura(p, l); break;
            case UNCUT: if (b) Burner.lance(p, l); else uncuttable(p, l); break;
            case BEAR: if (b) Burner.pillars(p, l); else bearGarbs(p, l); break;
            case BEHEAD: behead(p, l, b); break;
            case DASH: dash(p, l, b); break;
            case BLOW: if (b) Burner.breath(p, l); else blow(p, l); break;
            case BURNER_ID: toggleBurner(p); break;
            case SUPERNOVA: Supernova.start(p, l); break;
            case GUARD: guard(p, l); break;
            default: break;
        }
        BURN_NOW = false;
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
            Fx.s(l, ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 3, 0.5, 0.5, 0.5, 0);
        } else {
            set(p, RED, false);
            set(p, FUSION, false);
            set(p, BURNER, false);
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
        msg(p, on ? "§4§lOJO ROJO §r§c- intencion asesina desatada (x30)" : "§7Ojo Rojo desactivado");
        if (on) p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1f, 0.6f);
        sync(p);
    }

    private static void setFusion(ServerPlayer p, boolean on) {
        set(p, FUSION, on);
        if (on) set(p, RED, false);
        clearEffects(p);
        syncHealthMod(p);
        if (on) {
            msg(p, "§5§lFUSION LOHUMLAGHA §r§d- intocable (x50)");
            p.level().playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8f, 1.2f);
        } else msg(p, "§7Fusion desactivada");
        sync(p);
    }

    private static void toggleBurner(ServerPlayer p) {
        boolean on = !is(p, BURNER);
        set(p, BURNER, on);
        ServerLevel l = (ServerLevel) p.level();
        if (on) {
            msg(p, "§b§l¡Préstame tu fuerza, coleta de caballo!");
            p.sendSystemMessage(Component.literal("§b<Great> §f¡Préstame tu fuerza, coleta de caballo!"));
            p.sendSystemMessage(Component.literal("§7Modo Burner: tus teclas lanzan fuego azul. Mantén ALT + tecla para usar la versión normal de Great."));
            anim(p, A_BURNER, 30);
            Burner.activate(p, l);
        } else {
            msg(p, "§7Modo Burner desactivado");
            p.sendSystemMessage(Component.literal("§7Modo Burner desactivado. Mantén ALT + tecla para usar la versión Burner."));
        }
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

    private static final int[] STR = { 2, 9, 19 };
    private static final int[] HASTE = { 2, 5, 9 };
    private static final int[] SPEED = { 1, 3, 4 };
    private static final int[] JUMP = { 1, 3, 4 };
    private static final int[] RES = { 1, 3, 4 };

    static void clearEffects(ServerPlayer p) { for (MobEffect e : OWN_EFFECTS) p.removeEffect(e); }

    private static void ensure(ServerPlayer p, MobEffect e, int amp) {
        MobEffectInstance cur = p.getEffect(e);
        if (cur == null || cur.getAmplifier() != amp || cur.getDuration() <= 15) {
            p.addEffect(new MobEffectInstance(e, 40, amp, true, false, false));
        }
    }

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
        guardTick(p);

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

        if (p.tickCount % 2 == 0) {
            double x = p.getX(), y = p.getY(), z = p.getZ();
            if (t == 1) {
                Fx.s(l, ParticleTypes.SMOKE, x, y + 0.2, z, 1, 0.3, 0.1, 0.3, 0.01);
            } else if (t == 2) {
                Fx.s(l, RED_DUST, x, y + 1.0, z, 5, 0.45, 0.9, 0.45, 0);
                Fx.s(l, ParticleTypes.FLAME, x, y + 0.1, z, 2, 0.3, 0.05, 0.3, 0.02);
            } else {
                Fx.s(l, VIOLET, x, y + 1.0, z, 6, 0.5, 1.0, 0.5, 0);
                Fx.s(l, ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.5, z, 4, 0.4, 0.7, 0.4, 0.03);
                Fx.s(l, ParticleTypes.END_ROD, x, y + 1.0, z, 1, 0.6, 1.0, 0.6, 0.01);
            }
            if (is(p, BURNER)) {   // llamas azules en las manos y la cabeza
                Vec3 fh = Vec3.directionFromRotation(0, p.getYRot());
                Vec3 right = new Vec3(-fh.z, 0, fh.x);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 h = p.position().add(fh.scale(0.35)).add(right.scale(0.45 * s)).add(0, 1.0, 0);
                    Fx.s(l, ParticleTypes.SOUL_FIRE_FLAME, h.x, h.y, h.z, 4, 0.12, 0.2, 0.12, 0.03);
                }
                Fx.s(l, ParticleTypes.SOUL_FIRE_FLAME, x, y + 1.9, z, 2, 0.25, 0.3, 0.25, 0.04);
            }
        }
    }

    public static void rescueFromVoid(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        BlockPos sp = l.getSharedSpawnPos();
        p.teleportTo(l, sp.getX() + 0.5, sp.getY() + 1, sp.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.fallDistance = 0;
    }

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
        Fx.ring(l, ParticleTypes.CLOUD, p.position().add(0, 0.3, 0), new Vec3(0, 1, 0), r, (int) (r * 6), 0);
        Fx.s(l, ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0);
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
        msg(p, "§8§lBlack Blood §r§7invocada (poder x15)");
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1f, 0.5f);
    }

    // =====================================================================
    //  Tecnicas normales (con animacion de preparacion y golpe)
    // =====================================================================

    /** Expulsion masiva de aire: empuja todo lo que apunte SIN danarlo. */
    private static void blow(ServerPlayer p, ServerLevel l) {
        if (cd(p, BLOW, 40)) return;
        anim(p, A_BLOW, 18);
        Scheduler.later(7, () -> { if (valid(p)) doBlow(p, (ServerLevel) p.level()); });
    }

    private static void doBlow(ServerPlayer p, ServerLevel l) {
        int t = tier(p);
        double range = 12 * reach(p);                      // 12 / 36 / 72 bloques
        double spread = t == 1 ? 0.45 : (t == 2 ? 0.7 : 1.0);   // el cono se ensancha
        double strength = Math.min(5.0, 2.2 + 1.3 * t);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(range * spread + 2);
        for (Entity e : l.getEntities(p, box, x -> x.isAlive() && !(x instanceof EnderDragonPart)
                && (x instanceof LivingEntity || x instanceof ItemEntity || x instanceof Projectile))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            if (along < 0 || along > range) continue;
            double perp = to.subtract(look.scale(along)).length();
            if (perp > along * spread + 1.5 + e.getBbWidth() / 2) continue;
            double s = strength * (1.0 - 0.5 * along / range);
            e.setDeltaMovement(look.x * s, look.y * s * 0.6 + 0.4, look.z * s);
            e.hurtMarked = true;
            e.fallDistance = 0;
            if (e instanceof LivingEntity le) {   // empuje sin dano: sin dano de caida
                le.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
            }
        }
        if (t >= 2) {   // se llevan hojas, nieve, telaranas y fuego
            for (double i = 2; i <= Math.min(range, 24); i += 2) {
                Vec3 c = eye.add(look.scale(i));
                int r = (int) Math.min(3, Math.max(1, i * spread * 0.5));
                for (int dx = -r; dx <= r; dx++)
                    for (int dy = -r; dy <= r; dy++)
                        for (int dz = -r; dz <= r; dz++) {
                            BlockPos bp = BlockPos.containing(c.add(dx, dy, dz));
                            BlockState s = l.getBlockState(bp);
                            if (s.is(BlockTags.LEAVES) || s.is(BlockTags.FIRE) || s.is(Blocks.SNOW) || s.is(Blocks.COBWEB)) {
                                l.setBlock(bp, Blocks.AIR.defaultBlockState(), 2 | 16);
                            }
                        }
            }
        }
        double step = Math.max(1.5, range / 14.0);
        for (double i = 1.0; i <= range; i += step) {
            Vec3 c = eye.add(look.scale(i));
            double r = 0.5 + i * spread;
            Fx.ring(l, ParticleTypes.CLOUD, c, look, r, Math.min(26, 8 + (int) (r * 2)), 0.9);
            if (t >= 2) Fx.ring(l, ParticleTypes.POOF, c, look, r * 0.6, 8, 0.7);
        }
        Fx.vel(l, ParticleTypes.SONIC_BOOM, eye.add(look.scale(1.5)), look, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 3f, 0.6f);
        l.playSound(null, p.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 2f, 0.5f);
    }

    /** Punetazo de presion de aire: 5 bloques -> 15 (Ojo Rojo) -> 30 (Fusion). */
    private static void punch(ServerPlayer p, ServerLevel l) {
        if (cd(p, PUNCH, 10)) return;
        anim(p, A_PUNCH, 14);
        swing(p);
        Scheduler.later(5, () -> { if (valid(p)) doPunch(p, (ServerLevel) p.level()); });
    }

    private static void doPunch(ServerPlayer p, ServerLevel l) {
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
        if (t >= 2) {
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
        Vec3 fist = eye.add(look.scale(1.2)).add(0, -0.3, 0);
        Fx.s(l, ParticleTypes.EXPLOSION, fist.x, fist.y, fist.z, 1, 0, 0, 0, 0);
        double step = Math.max(1.0, range / 14.0);
        for (double i = 1.5; i <= range; i += step) {
            Vec3 c = eye.add(look.scale(i));
            double r = 0.4 + (i / range) * width;
            Fx.ring(l, ParticleTypes.CLOUD, c, look, r, 10 + t * 4, 0.6);
            if (t >= 2) Fx.ring(l, t == 3 ? Fx.dust(0.7f, 0.4f, 1f, 1.4f) : Fx.dust(0.9f, 0.1f, 0.1f, 1.4f), c, look, r * 0.8, 10, 0);
        }
        Vec3 end = eye.add(look.scale(range));
        Fx.p(l, ParticleTypes.EXPLOSION, end, 2, width * 0.5, 0);
        Fx.p(l, ParticleTypes.CLOUD, end, 25, width, 0.2);
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5f, 1.4f - 0.2f * t);
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 2f, 0.6f);
    }

    /** "Five Steps Back": arco de 180 -> 240 -> 360 grados, radio 5 -> 10 -> 20. */
    private static void cleave(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, CLEAVE, 20)) return;
        anim(p, A_CLEAVE, 18);
        swing(p);
        Scheduler.later(6, () -> { if (valid(p)) doCleave(p, (ServerLevel) p.level()); });
    }

    private static void doCleave(ServerPlayer p, ServerLevel l) {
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
        for (int a = -half; a <= half; a += 12) {
            Vec3 dir = rot(h, Math.toRadians(a));
            for (double r = 2; r <= range; r += rs) {
                Vec3 c = p.position().add(0, 1.2, 0).add(dir.scale(r));
                Fx.s(l, t == 3 ? VIOLET : (t == 2 ? RED_DUST : BLACK), c.x, c.y, c.z, 1, 0.1, 0.2, 0.1, 0);
                if (r + rs > range) Fx.s(l, ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            }
        }
        Fx.ring(l, ParticleTypes.CLOUD, p.position().add(0, 0.2, 0), new Vec3(0, 1, 0), range, (int) (range * 5), 0);
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2f, 0.5f);
    }

    /** Aura de espada: largo 10 -> 30 -> 60. Destruye proyectiles. */
    private static void aura(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, AURA, 15)) return;
        anim(p, A_AURA, 16);
        swing(p);
        Scheduler.later(5, () -> { if (valid(p)) doAura(p, (ServerLevel) p.level()); });
    }

    private static void doAura(ServerPlayer p, ServerLevel l) {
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
                Fx.s(l, t == 3 ? VIOLET : (t == 2 ? RED_DUST : BLACK), pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
            }
            AABB b = new AABB(c, c).inflate(step / 2 + half * 0.6, 2.5 * Math.sqrt(area(p)), step / 2 + half * 0.6);
            for (Entity e : targets(l, p, b)) if (done.add(e)) hit(l, p, e, (float) (20 * dm));
            for (Projectile pr : l.getEntitiesOfClass(Projectile.class, b)) {
                if (pr.getOwner() != p) pr.discard();
            }
        }
        l.playSound(null, p.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1f, 1.5f);
    }

    /** Corte Incortable: largo 8 -> 24 -> 48. */
    private static void uncuttable(ServerPlayer p, ServerLevel l) {
        if (!needSword(p) || cd(p, UNCUT, 30)) return;
        anim(p, A_UNCUT, 16);
        swing(p);
        Scheduler.later(6, () -> { if (valid(p)) doUncut(p, (ServerLevel) p.level()); });
    }

    private static void doUncut(ServerPlayer p, ServerLevel l) {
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
                if (t == 1) hit(l, p, e, (float) (60 * dmg(p))); else slay(e, kill);
            }
        }
        for (int i = 1; i <= (int) len; i++) {
            Vec3 c = eye.add(look.scale(i));
            for (int j = -halfW; j <= halfW; j++)
                for (int k = -halfH; k <= halfH; k++)
                    cut(l, BlockPos.containing(c.add(right.scale(j)).add(0, k, 0)), maxH);
            Fx.s(l, t == 3 ? VIOLET : RED_DUST, c.x, c.y, c.z, 3, 0.3, 0.3, 0.3, 0);
            Fx.s(l, ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            Fx.s(l, ParticleTypes.END_ROD, c.x, c.y, c.z, 1, 0.05, 0.05, 0.05, 0.01);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_HURT, SoundSource.PLAYERS, 1.5f, 0.5f);
    }

    /** Bear Garbs: zanja de 40 -> 64 -> 96 bloques. Requiere bendicion de Bear. */
    private static void bearGarbs(ServerPlayer p, ServerLevel l) {
        if (!needBless(p) || !needSword(p) || cd(p, BEAR, 200)) return;
        anim(p, A_BEAR, 34);
        swing(p);
        msg(p, "§6§lCheonhayangdan: Bear Garbs");
        Scheduler.later(22, () -> { if (valid(p)) doBear(p, (ServerLevel) p.level()); });
    }

    private static void doBear(ServerPlayer p, ServerLevel l) {
        int t = tier(p);
        int len = t == 3 ? 96 : (t == 2 ? 64 : 40);
        int halfW = t;
        Vec3 h = flat(p), right = new Vec3(-h.z, 0, h.x), o = p.position();
        DamageSource src = cosmic(l, p);
        AABB zone = new AABB(o, o.add(h.scale(len))).inflate(8 + 4 * t, 40, 8 + 4 * t);
        for (Entity e : targets(l, p, zone)) slay(e, src);
        int by = (int) Math.floor(o.y);
        for (int i = 1; i <= len; i++) {
            Vec3 c = o.add(h.scale(i));
            if (!l.hasChunkAt(BlockPos.containing(c))) break;
            for (int j = -halfW; j <= halfW; j++) {
                BlockPos b = BlockPos.containing(c.add(right.scale(j)));
                for (int y = by - 16; y <= by + 8; y++) cut(l, new BlockPos(b.getX(), y, b.getZ()), Float.MAX_VALUE);
            }
            if (i % 2 == 0) {
                for (int y = -16; y <= 64; y += 6)
                    Fx.s(l, ParticleTypes.END_ROD, c.x, o.y + y, c.z, 2, 0.1, 0.1, 0.1, 0.02);
                Fx.s(l, ParticleTypes.SWEEP_ATTACK, c.x, o.y + 1, c.z, 1, 0.3, 1.5, 0.3, 0);
            }
            if (i % 20 == 10) lightning(l, c);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3f, 0.4f);
        l.playSound(null, p.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 3f, 0.5f);
    }

    /** Decapitacion cosmica: alcance 16 -> 48 -> 96. Con burn = true es el "Meteoro Azul" (modo Burner). */
    static void behead(ServerPlayer p, ServerLevel l, boolean burn) {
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
        final Entity target = best;
        anim(p, A_BEHEAD, 12);
        swing(p);
        Scheduler.later(4, () -> {
            if (!valid(p) || !target.isAlive()) return;
            ServerLevel lv = (ServerLevel) p.level();
            Vec3 from = p.position().add(0, 1, 0);
            Vec3 c = target.getBoundingBox().getCenter(), fh = flat(p);
            double back = Math.max(1.5, target.getBbWidth() + 1.0);
            p.teleportTo(lv, c.x - fh.x * back, target.getY(), c.z - fh.z * back, p.getYRot(), p.getXRot());
            p.fallDistance = 0;
            if (burn) Fx.line(lv, ParticleTypes.SOUL_FIRE_FLAME, from, c, 40);
            else Fx.line(lv, RED_DUST, from, c, 30);
            slay(target, cosmic(lv, p));
            if (!target.isAlive() || target instanceof EnderDragonPart || target instanceof EnderDragon) {
                ItemStack head = head(target);
                if (!head.isEmpty()) lv.addFreshEntity(new ItemEntity(lv, c.x, c.y, c.z, head));
            }
            if (t >= 2 || burn) {
                double r = 3 * area(p);
                for (Entity e : targets(lv, p, new AABB(c, c).inflate(r))) {
                    if (e != target) { hit(lv, p, e, (float) (40 * dmg(p))); if (burn) Burner.ignite(e, 10); }
                }
                if (burn) { Fx.p(lv, ParticleTypes.SOUL_FIRE_FLAME, c, 80, r * 0.5, 0.2); Burner.groundFire(lv, c, 160); }
            }
            Fx.s(lv, ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 6, 0.6, 0.6, 0.6, 0);
            Fx.s(lv, RED_DUST, c.x, c.y, c.z, 30, 0.6, 0.8, 0.6, 0);
            lightning(lv, c);
            lv.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 2f, 0.4f);
        });
    }

    /** Propulsion: velocidad 1.2 -> 2.2 -> 3.5. Cada salto genera una explosion de presion de aire en los pies. Agachado = frenar. */
    private static void dash(ServerPlayer p, ServerLevel l, boolean burn) {
        if (cd(p, DASH, 4)) return;
        p.fallDistance = 0;
        if (p.isShiftKeyDown()) {
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            return;
        }
        int t = tier(p);
        double s = (t == 1 ? 1.2 : (t == 2 ? 2.2 : 3.5)) * (burn ? 1.3 : 1.0);
        feetBurst(p, l, burn, t);
        anim(p, A_DASH, 10);
        p.setDeltaMovement(p.getLookAngle().scale(s));
        p.hurtMarked = true;
        if (burn) {
            for (int k = 0; k < 8; k++) {
                Scheduler.later(k + 1, () -> {
                    if (!valid(p)) return;
                    ServerLevel lv = (ServerLevel) p.level();
                    Vec3 c = p.position().add(0, 1, 0);
                    Fx.s(lv, Burner.BLUE, c.x, c.y, c.z, 14, 0.4, 0.5, 0.4, 0.06);
                    Fx.s(lv, ParticleTypes.FLAME, c.x, c.y, c.z, 5, 0.3, 0.4, 0.3, 0.02);
                    for (Entity e : targets(lv, p, p.getBoundingBox().inflate(2.0))) {
                        hit(lv, p, e, (float) (4 * dmg(p)));
                        Burner.ignite(e, 6);
                    }
                });
            }
        }
    }

    /** Explosion de presion de aire (o de fuego azul en Burner) bajo los pies al impulsarse. */
    private static void feetBurst(ServerPlayer p, ServerLevel l, boolean burn, int t) {
        Vec3 feet = p.position().add(0, 0.15, 0);
        double r = 2.5 + 1.2 * t;
        Fx.radial(l, burn ? Burner.BLUE : ParticleTypes.CLOUD, feet, 32, 0.9 + 0.2 * t, 0.05);
        Fx.radial(l, burn ? ParticleTypes.FLAME : ParticleTypes.POOF, feet, 22, 0.6, 0.1);
        Fx.ring(l, burn ? Burner.BLUE : ParticleTypes.CLOUD, feet, new Vec3(0, 1, 0), r * 0.5, 20, 0);
        Fx.p(l, ParticleTypes.EXPLOSION, feet, 2, 0.6, 0);
        Fx.p(l, burn ? Burner.BLUE : ParticleTypes.CLOUD, feet, 30, 0.5, 0.25);
        for (Entity e : targets(l, p, p.getBoundingBox().inflate(r))) {
            knock(e, e.position().subtract(p.position()), 1.2 + 0.4 * t, 0.5);
            if (burn) { hit(l, p, e, (float) (3 * dmg(p))); Burner.ignite(e, 6); }
        }
        if (burn) {
            for (int k = 0; k < 6; k++) {
                double a = Math.PI * 2 * k / 6;
                Burner.groundFire(l, feet.add(Math.cos(a) * 1.8, 0, Math.sin(a) * 1.8), 80);
            }
            Fx.flame(l, feet, 1.4, 2.2, 12);
            l.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2f, 0.7f);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5f, 1.2f);
        l.playSound(null, p.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    // =====================================================================
    //  Guardia de la espada: bloquea TODO el dano como un escudo
    // =====================================================================
    private static final Map<UUID, Long> GUARD_UNTIL = new HashMap<>();
    private static final Map<UUID, Entity> GUARD_FX = new HashMap<>();
    private static final Map<UUID, Long> GUARD_SPARK = new HashMap<>();

    public static boolean guarding(Player p) { return GUARD_UNTIL.containsKey(p.getUUID()); }

    private static void guard(ServerPlayer p, ServerLevel l) {
        if (guarding(p)) { endGuard(p, true); return; }
        if (!needSword(p) || cd(p, GUARD, 40)) return;
        GUARD_UNTIL.put(p.getUUID(), p.level().getGameTime() + 200);
        msg(p, "§b§lGuardia §r§7activa (10 s): bloquea todo el daño. Pulsa I para bajarla");
        l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1f, 1.6f);
        sync(p);
    }

    public static void endGuard(ServerPlayer p, boolean notify) {
        UUID id = p.getUUID();
        boolean was = GUARD_UNTIL.remove(id) != null;
        Entity e = GUARD_FX.remove(id);
        if (e != null && !e.isRemoved()) e.discard();
        GUARD_SPARK.remove(id);
        if (was) {
            sync(p);
            if (notify) msg(p, "§7Guardia baja");
        }
    }

    static void guardTick(ServerPlayer p) {
        if (!guarding(p)) return;
        UUID id = p.getUUID();
        if (p.level().getGameTime() >= GUARD_UNTIL.get(id) || !holdsSword(p)) { endGuard(p, true); return; }
        Vec3 look = p.getLookAngle();
        Vec3 pos = p.getEyePosition().add(look.scale(1.1)).add(0, -0.3, 0);
        Entity e = GUARD_FX.get(id);
        if (e == null || e.isRemoved()) {
            e = Fx.block((ServerLevel) p.level(), "minecraft:light_blue_stained_glass", pos, p.getYRot(), p.getXRot(),
                    2.4, 3.0, 0.12, -1.2, -1.5, -0.06, 0, 6);
            if (e != null) GUARD_FX.put(id, e);
        } else {
            e.setPos(pos.x, pos.y, pos.z);
            e.setYRot(p.getYRot());
            e.setXRot(p.getXRot());
        }
    }

    /** Efectos cuando la guardia bloquea un golpe (el evento cancela el dano). */
    public static void blockHit(ServerPlayer p, DamageSource src) {
        ServerLevel l = (ServerLevel) p.level();
        Entity att = src.getEntity();
        if (att instanceof LivingEntity la && la != p) knock(la, la.position().subtract(p.position()), 0.8, 0.2);
        long now = l.getGameTime();
        Long last = GUARD_SPARK.get(p.getUUID());
        if (last != null && now - last < 5) return;   // evita spam con danos continuos (fuego...)
        GUARD_SPARK.put(p.getUUID(), now);
        Vec3 c = p.getEyePosition().add(p.getLookAngle().scale(1.1)).add(0, -0.3, 0);
        Fx.p(l, ParticleTypes.ELECTRIC_SPARK, c, 25, 0.6, 0.3);
        Fx.p(l, ParticleTypes.CRIT, c, 15, 0.6, 0.3);
        Fx.ring(l, ParticleTypes.END_ROD, c, p.getLookAngle(), 1.2, 16, 0.1);
        l.playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 2f, 0.8f);
        l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 1.8f);
    }

    // =====================================================================
    //  Utilidades (compartidas con Burner y Supernova)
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
        SKILL_HIT = true;
        try { e.hurt(l.damageSources().playerAttack(p), amount); } finally { SKILL_HIT = false; }
    }

    static void slay(Entity e, DamageSource src) {
        SKILL_HIT = true;
        try { e.hurt(src, 100000f); } finally { SKILL_HIT = false; }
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

    static void lightning(ServerLevel l, Vec3 at) {
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(l);
        if (b == null) return;
        b.moveTo(at.x, at.y, at.z);
        b.setVisualOnly(true);
        l.addFreshEntity(b);
    }

    static Vec3 flat(ServerPlayer p) { return Vec3.directionFromRotation(0, p.getYRot()); }

    static Vec3 rot(Vec3 v, double a) {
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
