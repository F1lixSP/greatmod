package com.great.greatmod;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.LogicalSide;

@Mod.EventBusSubscriber(modid = GreatMod.MODID)
public class GreatEvents {

    private static boolean COUNTER = false;   // evita bucles de contraataque

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.side != LogicalSide.SERVER) return;
        if (e.player instanceof ServerPlayer p && Abilities.active(p)) Abilities.tick(p);
    }

    /** 2. Invulnerabilidad absoluta + 3. reflejos (contraataque). */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !Abilities.active(p)) return;
        DamageSource s = e.getSource();
        if (s.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;      // void, /kill, corte cosmico
        Entity att = s.getEntity();
        if (att instanceof LivingEntity la && la != p) {
            // Un Sword Saint con la Black Blood si puede rasguñarlo
            if (la.getMainHandItem().getItem() instanceof BlackBloodGreatsword) return;
            if (s.getDirectEntity() == att && !COUNTER && p.distanceTo(la) < 8) {
                COUNTER = true;
                try {
                    la.hurt(p.level().damageSources().playerAttack(p), (float) (8 * Abilities.mult(p)));
                    Abilities.knock(la, la.position().subtract(p.position()), 1.2, 0.3);
                } finally {
                    COUNTER = false;
                }
            }
        }
        e.setCanceled(true);
    }

    /** Solo un rasguño si lo golpea alguien con la Black Blood. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && Abilities.active(p)
                && e.getSource().getEntity() instanceof LivingEntity la
                && la.getMainHandItem().getItem() instanceof BlackBloodGreatsword) {
            e.setAmount(Math.min(e.getAmount(), 2.0f));
        }
    }

    /** 1. Fuerza trascendente: el dano de Great atraviesa la armadura. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && Abilities.active(p) && e.getEntity() != p) {
            if (e.getEntity() instanceof ServerPlayer v && Abilities.active(v)) return;
            e.setAmount(Math.max(e.getAmount(), (float) (40 * Abilities.mult(p))));
        }
    }

    /** Caidas: sin dano, y si es larga hace onda de choque + crater. */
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

        // 6. Herencia de Bear: no puede morir (salvo /kill o vacio)
        if (v instanceof ServerPlayer p && Abilities.active(p) && Abilities.is(p, Abilities.BLESSED)) {
            boolean admin = s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && s.getEntity() == null;
            if (!admin) {
                e.setCanceled(true);
                p.setHealth(p.getMaxHealth());
                return;
            }
        }

        if (s.getEntity() instanceof ServerPlayer k && Abilities.active(k) && v != k) {
            // Prueba de dignidad ante Bear
            if ((v instanceof EnderDragon || v instanceof WitherBoss) && !Abilities.is(k, Abilities.BLESSED)) {
                Abilities.bless(k);
            }
            // 7. Ojo Rojo automatico: 4 muertes en 10 segundos
            CompoundTag d = k.getPersistentData();
            long now = k.level().getGameTime();
            int n = (now - d.getLong("great_rage_t") <= 200) ? d.getInt("great_rage_n") + 1 : 1;
            d.putLong("great_rage_t", now);
            d.putInt("great_rage_n", n);
            if (n >= 4 && !Abilities.is(k, Abilities.RED)) Abilities.setRed(k, true);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        CompoundTag o = e.getOriginal().getPersistentData();
        CompoundTag n = e.getEntity().getPersistentData();
        for (String k : Abilities.ALL_KEYS) n.putBoolean(k, o.getBoolean(k));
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
                    p.sendSystemMessage(Component.literal("Estado de Great reiniciado"));
                    return 1;
                })));
    }
}
