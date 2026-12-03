package com.great.greatmod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Tareas retrasadas (para animaciones con preparacion) y fuegos azules temporales. */
@Mod.EventBusSubscriber(modid = GreatMod.MODID)
public class Scheduler {
    private static class Task { long at; Runnable r; }
    private static class Fire { ServerLevel l; BlockPos pos; long until; }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> ADD = new ArrayList<>();
    private static final List<Fire> FIRES = new ArrayList<>();
    private static long now = 0;

    public static void later(int ticks, Runnable r) {
        Task t = new Task();
        t.at = now + Math.max(1, ticks);
        t.r = r;
        ADD.add(t);
    }

    /** Pone fuego azul (que se apaga solo) si el bloque esta libre y tiene suelo firme debajo. */
    public static void soulFire(ServerLevel l, BlockPos pos, int lifeTicks) {
        if (FIRES.size() > 600) return;
        if (!l.getBlockState(pos).isAir()) return;
        BlockPos below = pos.below();
        if (!l.getBlockState(below).isFaceSturdy(l, below, Direction.UP)) return;
        l.setBlock(pos, Blocks.SOUL_FIRE.defaultBlockState(), 2 | 16);
        Fire f = new Fire();
        f.l = l; f.pos = pos; f.until = now + lifeTicks;
        FIRES.add(f);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        now++;
        TASKS.addAll(ADD);
        ADD.clear();
        List<Task> run = new ArrayList<>();
        Iterator<Task> it = TASKS.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (t.at <= now) { run.add(t); it.remove(); }
        }
        for (Task t : run) {
            try { t.r.run(); } catch (Exception ex) { ex.printStackTrace(); }
        }
        Iterator<Fire> fi = FIRES.iterator();
        while (fi.hasNext()) {
            Fire f = fi.next();
            if (f.until <= now) {
                if (f.l.getBlockState(f.pos).is(Blocks.SOUL_FIRE)) f.l.setBlock(f.pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                fi.remove();
            }
        }
    }
}
