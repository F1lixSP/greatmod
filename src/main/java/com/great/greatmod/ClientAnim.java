package com.great.greatmod;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Animaciones en curso (solo cliente). */
public class ClientAnim {
    public static class Entry { public int anim; public long start; public int dur; }

    private static final Map<UUID, Entry> M = new HashMap<>();

    public static void start(UUID id, int anim, int dur) {
        Level lv = Minecraft.getInstance().level;
        if (lv == null) return;
        Entry e = new Entry();
        e.anim = anim; e.start = lv.getGameTime(); e.dur = Math.max(1, dur);
        M.put(id, e);
    }

    public static Entry get(UUID id) { return M.get(id); }

    /** Progreso 0..1, o -1 si no hay animacion activa. */
    public static float progress(UUID id, float partial) {
        Entry e = M.get(id);
        Level lv = Minecraft.getInstance().level;
        if (e == null || lv == null) return -1f;
        float t = (lv.getGameTime() - e.start + partial) / e.dur;
        if (t >= 1f) { M.remove(id); return -1f; }
        return Math.max(0f, t);
    }

    public static void clear() { M.clear(); }
}
