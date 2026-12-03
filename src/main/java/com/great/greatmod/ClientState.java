package com.great.greatmod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Estado visual de cada jugador Great, tal como lo conoce el cliente (0 = normal, 1 = Great, 2 = Ojo Rojo, 3 = Fusion). */
public class ClientState {
    private static final Map<UUID, Integer> M = new ConcurrentHashMap<>();

    public static void set(UUID id, int state) {
        if (state <= 0) M.remove(id); else M.put(id, state);
    }

    public static int get(UUID id) { return M.getOrDefault(id, 0); }

    public static void clear() { M.clear(); }
}
