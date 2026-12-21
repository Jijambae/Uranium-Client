package com.example.client.world;

import com.example.TemplateMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Local, per-server and per-dimension waypoint storage. No waypoint data is sent to servers. */
public final class WaypointManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int[] COLORS = {
            0xFFB36BFF, 0xFF62C6FF, 0xFFFFC45C, 0xFF78D99A,
            0xFFFF7F91, 0xFFB9C2D0, 0xFFFFA86B, 0xFF7ED7D0
    };
    private static final List<Waypoint> WAYPOINTS = new ArrayList<>();
    private static String contextKey;
    private static String serverLabel = "Not connected";
    private static String dimensionLabel = "Unknown dimension";
    private static String selectedId;
    private static Path activeFile;

    private WaypointManager() { }

    public record Waypoint(String id, String name, int x, int y, int z, int color, boolean visible) { }

    public static synchronized List<Waypoint> getWaypoints() {
        ensureContext();
        return List.copyOf(WAYPOINTS);
    }

    public static synchronized Waypoint getSelected() {
        ensureContext();
        if (selectedId == null) return null;
        for (Waypoint waypoint : WAYPOINTS) if (waypoint.id().equals(selectedId)) return waypoint;
        selectedId = null;
        return null;
    }

    public static synchronized String getServerLabel() { ensureContext(); return serverLabel; }
    public static synchronized String getDimensionLabel() { ensureContext(); return dimensionLabel; }

    public static synchronized Waypoint addCurrent(String requestedName) {
        ensureContext();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || WAYPOINTS.size() >= 128) return null;
        String name = sanitizeName(requestedName, "Waypoint " + (WAYPOINTS.size() + 1));
        int x = (int) Math.floor(minecraft.player.getX());
        int y = (int) Math.floor(minecraft.player.getY());
        int z = (int) Math.floor(minecraft.player.getZ());
        int color = COLORS[WAYPOINTS.size() % COLORS.length];
        Waypoint waypoint = new Waypoint(UUID.randomUUID().toString(), name, x, y, z, color, true);
        WAYPOINTS.add(waypoint);
        if (selectedId == null) selectedId = waypoint.id();
        save();
        return waypoint;
    }

    public static synchronized Waypoint addAt(String requestedName, int x, int y, int z) {
        ensureContext();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || activeFile == null
                || WAYPOINTS.size() >= 128) return null;
        String name = sanitizeName(requestedName, "Waypoint " + (WAYPOINTS.size() + 1));
        int color = COLORS[WAYPOINTS.size() % COLORS.length];
        Waypoint waypoint = new Waypoint(UUID.randomUUID().toString(), name, x, y, z, color, true);
        WAYPOINTS.add(waypoint);
        if (selectedId == null) selectedId = waypoint.id();
        save();
        return waypoint;
    }

    public static synchronized boolean update(String id, String requestedName, int x, int y, int z) {
        ensureContext();
        if (id == null) return false;
        for (int i = 0; i < WAYPOINTS.size(); i++) {
            Waypoint old = WAYPOINTS.get(i);
            if (!old.id().equals(id)) continue;
            String name = sanitizeName(requestedName, old.name());
            WAYPOINTS.set(i, new Waypoint(old.id(), name, x, y, z, old.color(), old.visible()));
            save();
            return true;
        }
        return false;
    }

    public static synchronized void cycleColor(String id) {
        ensureContext();
        if (id == null) return;
        for (int i = 0; i < WAYPOINTS.size(); i++) {
            Waypoint old = WAYPOINTS.get(i);
            if (!old.id().equals(id)) continue;
            int colorIndex = 0;
            for (int j = 0; j < COLORS.length; j++) {
                if (COLORS[j] == old.color()) {
                    colorIndex = (j + 1) % COLORS.length;
                    break;
                }
            }
            WAYPOINTS.set(i, new Waypoint(old.id(), old.name(), old.x(), old.y(), old.z(),
                    COLORS[colorIndex], old.visible()));
            save();
            return;
        }
    }

    private static String sanitizeName(String requestedName, String fallback) {
        String name = requestedName == null ? "" : requestedName.trim();
        if (name.isEmpty()) name = fallback;
        return name.length() > 32 ? name.substring(0, 32) : name;
    }

    public static synchronized boolean remove(String id) {
        ensureContext();
        boolean removed = WAYPOINTS.removeIf(waypoint -> waypoint.id().equals(id));
        if (removed) {
            if (id.equals(selectedId)) selectedId = WAYPOINTS.isEmpty() ? null : WAYPOINTS.get(0).id();
            save();
        }
        return removed;
    }

    public static synchronized void select(String id) {
        ensureContext();
        boolean exists = WAYPOINTS.stream().anyMatch(waypoint -> waypoint.id().equals(id));
        selectedId = exists ? id : null;
        save();
    }

    public static synchronized void clearSelection() {
        ensureContext();
        selectedId = null;
        save();
    }

    public static synchronized void toggleVisibility(String id) {
        ensureContext();
        for (int i = 0; i < WAYPOINTS.size(); i++) {
            Waypoint waypoint = WAYPOINTS.get(i);
            if (waypoint.id().equals(id)) {
                WAYPOINTS.set(i, new Waypoint(waypoint.id(), waypoint.name(), waypoint.x(), waypoint.y(),
                        waypoint.z(), waypoint.color(), !waypoint.visible()));
                save();
                return;
            }
        }
    }

    public static synchronized List<Waypoint> byDistance() {
        ensureContext();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return List.copyOf(WAYPOINTS);
        List<Waypoint> sorted = new ArrayList<>(WAYPOINTS);
        sorted.sort(Comparator.comparingDouble(waypoint -> minecraft.player.distanceToSqr(
                waypoint.x() + 0.5, waypoint.y() + 0.5, waypoint.z() + 0.5)));
        return List.copyOf(sorted);
    }

    private static void ensureContext() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            contextKey = null;
            activeFile = null;
            WAYPOINTS.clear();
            selectedId = null;
            serverLabel = "Not connected";
            dimensionLabel = "Unknown dimension";
            return;
        }

        String serverKey = resolveServerKey(minecraft);
        String dimensionKey = minecraft.level.dimension().identifier().toString();
        String nextContext = serverKey + "|" + dimensionKey;
        if (nextContext.equals(contextKey)) return;

        contextKey = nextContext;
        serverLabel = serverKey.startsWith("singleplayer:")
                ? serverKey.substring("singleplayer:".length()) : serverKey.substring("server:".length());
        dimensionLabel = dimensionKey;
        activeFile = FabricLoader.getInstance().getConfigDir()
                .resolve("uranium-client").resolve("waypoints")
                .resolve(sha256(nextContext) + ".json");
        WAYPOINTS.clear();
        selectedId = null;
        load();
    }

    private static String resolveServerKey(Minecraft minecraft) {
        Object multiplayer = minecraft.getCurrentServer();
        if (multiplayer != null) {
            String address = readMember(multiplayer, "ip", "getIp");
            if (address.isBlank()) address = multiplayer.toString();
            return "server:" + address.trim().toLowerCase(java.util.Locale.ROOT);
        }
        Object integrated = minecraft.getSingleplayerServer();
        if (integrated != null) {
            Object worldData = readObjectMember(integrated, "getWorldData");
            String worldName = worldData == null ? "" : readMember(worldData, "getLevelName", "levelName");
            if (worldName.isBlank()) worldName = "Singleplayer World";
            return "singleplayer:" + worldName;
        }
        return "singleplayer:Local World";
    }

    private static Object readObjectMember(Object target, String methodName) {
        if (target == null) return null;
        try {
            Method method = target.getClass().getMethod(methodName);
            return method.invoke(target);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static String readMember(Object target, String... names) {
        if (target == null) return "";
        for (String name : names) {
            try {
                Field field = target.getClass().getField(name);
                Object value = field.get(target);
                if (value != null) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) { }
            try {
                Method method = target.getClass().getMethod(name);
                Object value = method.invoke(target);
                if (value != null) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) { }
            try {
                String getter = "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                Method method = target.getClass().getMethod(getter);
                Object value = method.invoke(target);
                if (value != null) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) { }
        }
        return "";
    }

    private static void load() {
        if (activeFile == null || !Files.isRegularFile(activeFile)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(activeFile, StandardCharsets.UTF_8)).getAsJsonObject();
            selectedId = root.has("selected") && root.get("selected").isJsonPrimitive()
                    ? root.get("selected").getAsString() : null;
            JsonArray array = root.has("waypoints") && root.get("waypoints").isJsonArray()
                    ? root.getAsJsonArray("waypoints") : new JsonArray();
            for (JsonElement element : array) {
                if (!element.isJsonObject()) continue;
                JsonObject item = element.getAsJsonObject();
                try {
                    String id = item.get("id").getAsString();
                    String name = item.get("name").getAsString();
                    int x = item.get("x").getAsInt();
                    int y = item.get("y").getAsInt();
                    int z = item.get("z").getAsInt();
                    int color = item.has("color") ? item.get("color").getAsInt() : COLORS[WAYPOINTS.size() % COLORS.length];
                    boolean visible = !item.has("visible") || item.get("visible").getAsBoolean();
                    if (!name.isBlank() && WAYPOINTS.size() < 128) {
                        WAYPOINTS.add(new Waypoint(id, name.substring(0, Math.min(32, name.length())), x, y, z, color, visible));
                    }
                } catch (RuntimeException invalidEntry) {
                    TemplateMod.LOGGER.warn("Ignoring invalid waypoint entry in {}", activeFile);
                }
            }
            if (selectedId != null && WAYPOINTS.stream().noneMatch(waypoint -> waypoint.id().equals(selectedId))) {
                selectedId = null;
            }
        } catch (Exception error) {
            TemplateMod.LOGGER.warn("Could not load Uranium waypoints from {}", activeFile, error);
            try {
                Path preserved = activeFile.resolveSibling(activeFile.getFileName() + ".corrupt-" + System.currentTimeMillis());
                Files.move(activeFile, preserved, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveError) {
                TemplateMod.LOGGER.warn("Could not preserve damaged waypoint data at {}", activeFile, moveError);
            }
        }
    }

    private static void save() {
        if (activeFile == null) return;
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", 1);
        root.addProperty("server", serverLabel);
        root.addProperty("dimension", dimensionLabel);
        if (selectedId != null) root.addProperty("selected", selectedId);
        JsonArray array = new JsonArray();
        for (Waypoint waypoint : WAYPOINTS) {
            JsonObject item = new JsonObject();
            item.addProperty("id", waypoint.id());
            item.addProperty("name", waypoint.name());
            item.addProperty("x", waypoint.x());
            item.addProperty("y", waypoint.y());
            item.addProperty("z", waypoint.z());
            item.addProperty("color", waypoint.color());
            item.addProperty("visible", waypoint.visible());
            array.add(item);
        }
        root.add("waypoints", array);
        Path temporary = activeFile.resolveSibling(activeFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(activeFile.getParent());
            Files.writeString(temporary, GSON.toJson(root), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temporary, activeFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, activeFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            TemplateMod.LOGGER.warn("Could not save Uranium waypoints to {}", activeFile, error);
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) result.append(String.format(java.util.Locale.ROOT, "%02x", item & 0xFF));
            return result.toString();
        } catch (Exception impossible) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
