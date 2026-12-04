package com.great.greatmod;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Animaciones en curso (solo cliente). */
public class ClientAnim {
    public static class Entry { public int anim; public long start; public int dur; }

    private static final Map<UUID, Entry> M = new HashMap<>();

    /** Si esta activo, al usar una habilidad en primera persona la camara pasa a tercera persona para ver la animacion. */
    public static boolean AUTO_CAM = true;
    private static CameraType prevCam = null;
    private static long restoreAt = 0;

    public static void start(UUID id, int anim, int dur) {
        Level lv = Minecraft.getInstance().level;
        if (lv == null) return;
        Entry e = new Entry();
        e.anim = anim; e.start = lv.getGameTime(); e.dur = Math.max(1, dur);
        M.put(id, e);
        Minecraft mc = Minecraft.getInstance();
        if (AUTO_CAM && mc.player != null && id.equals(mc.player.getUUID())) {
            if (mc.options.getCameraType().isFirstPerson()) {
                prevCam = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            if (prevCam != null) restoreAt = Math.max(restoreAt, lv.getGameTime() + dur + 8);
        }
    }

    /** Devuelve la camara a primera persona cuando termina la animacion. */
    public static void tickCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (prevCam != null && mc.level != null && mc.level.getGameTime() >= restoreAt) {
            mc.options.setCameraType(prevCam);
            prevCam = null;
        }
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

    public static void clear() { M.clear(); prevCam = null; }
}
