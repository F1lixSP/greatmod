package com.great.greatmod;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = GreatMod.MODID)
public class GreatEvents {

    private static boolean COUNTER = false;   // evita bucles de contraataque

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.side != LogicalSide.SERVER) return;
        if (e.player instanceof ServerPlayer p && Abilities.active(p)) Abilities.tick(p);
    }

    /** Fusion = intocable por todo (salvo /kill). Ojo Rojo = contraataca. */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        int t = Abilities.tier(p);
        if (t == 0) return;
        DamageSource s = e.getSource();

        // Guardia de la espada: bloquea TODO el dano (menos /kill y vacio)
        if (Abilities.guarding(p) && !(s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && s.getEntity() == null)) {
            Abilities.blockHit(p, s);
            e.setCanceled(true);
            return;
        }

        if (t == 3) {
            if (s.is(DamageTypes.GENERIC_KILL) && s.getEntity() == null) return;   // /kill de administrador
            if (s.is(DamageTypes.FELL_OUT_OF_WORLD)) Abilities.rescueFromVoid(p);
            counter(p, s);
            e.setCanceled(true);
            return;
        }
        if (s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (t == 2) counter(p, s);
    }

    private static void counter(ServerPlayer p, DamageSource s) {
        Entity att = s.getEntity();
        if (att instanceof LivingEntity la && la != p && s.getDirectEntity() == att && !COUNTER && p.distanceTo(la) < 8) {
            COUNTER = true;
            try {
                la.hurt(p.level().damageSources().playerAttack(p), (float) (8 * Abilities.dmg(p)));
                Abilities.knock(la, la.position().subtract(p.position()), 1.2, 0.3);
            } finally {
                COUNTER = false;
            }
        }
    }

    /**
     * Great recibe la mitad del dano (Ojo Rojo: 10%).
     * Y sus golpes normales se multiplican por su poder (x5 / x15 con espada / x30 / x50).
     */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            int t = Abilities.tier(p);
            if (t == 1) e.setAmount(e.getAmount() * 0.5f);
            else if (t == 2) e.setAmount(e.getAmount() * 0.1f);
        }
        if (e.getSource().getEntity() instanceof ServerPlayer a && e.getEntity() != a
                && !COUNTER && !Abilities.SKILL_HIT && e.getSource().getDirectEntity() == a) {
            if (Abilities.tier(a) > 0) e.setAmount(e.getAmount() * (float) Abilities.dmg(a));
        }
    }

    /** Ojo Rojo y Fusion: el golpe atraviesa la armadura con un dano minimo enorme. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && e.getEntity() != p) {
            int t = Abilities.tier(p);
            if (t < 2) return;
            e.setAmount(Math.max(e.getAmount(), t == 2 ? 30f : 100f));
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Abilities.active(p)) {
            e.setDamageMultiplier(0f);
            if (e.getDistance() >= 6f) Abilities.slam(p, e.getDistance());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity v = e.getEntity();
        DamageSource s = e.getSource();

        // Herencia de Bear: no puede morir (salvo /kill o vacio)
        if (v instanceof ServerPlayer p && Abilities.active(p) && Abilities.is(p, Abilities.BLESSED)) {
            boolean admin = s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && s.getEntity() == null;
            if (!admin) {
                e.setCanceled(true);
                p.setHealth(p.getMaxHealth());
                return;
            }
        }

        // Prueba de dignidad ante Bear
        if (s.getEntity() instanceof ServerPlayer k && Abilities.active(k) && v != k) {
            if ((v instanceof EnderDragon || v instanceof WitherBoss) && !Abilities.is(k, Abilities.BLESSED)) {
                Abilities.bless(k);
            }
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        CompoundTag o = e.getOriginal().getPersistentData();
        CompoundTag n = e.getEntity().getPersistentData();
        for (String k : Abilities.ALL_KEYS) n.putBoolean(k, o.getBoolean(k));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) Abilities.endGuard(p, false);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Abilities.syncHealthMod(p);
            Abilities.sync(p);
        }
    }

    /** Cuando alguien empieza a ver a un jugador Great, le mandamos su apariencia. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer) {
            int v = Abilities.visual(target);
            if (v > 0 && Net.CHANNEL != null) {
                Net.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new StatePacket(target.getUUID(), v));
            }
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("great")
                .then(Commands.literal("bless").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Abilities.bless(p);
                    return 1;
                }))
                .then(Commands.literal("unbless").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Abilities.set(p, Abilities.BLESSED, false);
                    p.sendSystemMessage(Component.literal("Bendicion de Bear removida"));
                    return 1;
                }))
                .then(Commands.literal("reset").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    for (String k : Abilities.ALL_KEYS) Abilities.set(p, k, false);
                    Abilities.clearEffects(p);
                    Abilities.syncHealthMod(p);
                    Abilities.sync(p);
                    p.sendSystemMessage(Component.literal("Estado de Great reiniciado"));
                    return 1;
                })));
    }
}
