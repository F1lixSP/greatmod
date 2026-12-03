package com.great.greatmod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Estado visual de cada Great: bits 0-1 = nivel (0..3), bit 2 = modo Burner. */
public class ClientState {
    private static final Map<UUID, Integer> M = new ConcurrentHashMap<>();

    public static void set(UUID id, int state) {
        if ((state & 3) <= 0) M.remove(id); else M.put(id, state);
    }

    public static int get(UUID id) { return M.getOrDefault(id, 0); }

    public static void clear() { M.clear(); }
}
