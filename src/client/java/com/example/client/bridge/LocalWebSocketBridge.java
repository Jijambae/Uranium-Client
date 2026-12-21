package com.example.client.bridge;

import com.example.TemplateMod;
import com.example.client.api.ClientTaskQueue;
import com.example.client.api.ControlEvent;
import com.example.client.api.ControlEventListener;
import com.example.client.api.ModuleControl;
import com.example.client.api.ModuleDescriptor;
import com.example.client.api.SettingDescriptor;
import com.example.client.core.ClientCore;
import com.example.client.xray.XrayBlockCatalog;
import com.example.client.xray.XrayBlockSelection;
import com.example.client.xray.XrayScanner;
import com.example.client.world.WaypointManager;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Loopback-only RFC 6455 bridge. All game-state reads and writes are marshalled to the client thread. */
public final class LocalWebSocketBridge implements AutoCloseable, ControlEventListener {
    public static final int PORT = 8765;
    private static final int MAX_FRAME_BYTES = 1_048_576;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private final ModuleControl control;
    private final ClientTaskQueue taskQueue;
    private final java.util.Set<Peer> peers = ConcurrentHashMap.newKeySet();
    private final Map<String, AuthFailureWindow> authFailures = new ConcurrentHashMap<>();
    private final ExecutorService clients = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "uranium-control-client"); thread.setDaemon(true); return thread;
    });
    private volatile boolean running;
    private ServerSocket server;
    private String token;
    private String sessionId;

    public LocalWebSocketBridge(ModuleControl control, ClientTaskQueue taskQueue) {
        this.control = control; this.taskQueue = taskQueue;
    }

    public synchronized void start() {
        if (running) return;
        try {
            token = createSessionToken();
            sessionId = UUID.randomUUID().toString();
            server = new ServerSocket(PORT, 16, InetAddress.getByName("127.0.0.1"));
            running = true;
            publishDiscoveryDescriptor();
            control.addListener(this);
            Thread acceptor = new Thread(this::acceptLoop, "uranium-control-acceptor");
            acceptor.setDaemon(true); acceptor.start();
            TemplateMod.LOGGER.info("Local control WebSocket ready on 127.0.0.1:{} (session {})", PORT, sessionId);
        } catch (IOException error) {
            running = false;
            TemplateMod.LOGGER.error("Could not start local control bridge on port {}", PORT, error);
        }
    }

    /** Creates a fresh bearer credential for this Minecraft process only. */
    private String createSessionToken() {
        // Revoke the legacy persistent credential: Stage22 uses per-process credentials only.
        try { Files.deleteIfExists(FabricLoader.getInstance().getConfigDir().resolve("template-mod/control-token.txt")); }
        catch (IOException ignored) { }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }


    /** Publishes a private local discovery descriptor for the companion desktop app. */
    private void publishDiscoveryDescriptor() throws IOException {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = (localAppData == null || localAppData.isBlank())
                ? Path.of(System.getProperty("user.home"), ".uranium")
                : Path.of(localAppData, "Uranium");
        Files.createDirectories(base);
        Path descriptor = base.resolve("bridge.json");
        JsonObject data = new JsonObject();
        data.addProperty("protocolVersion", 1);
        data.addProperty("sessionId", sessionId);
        data.addProperty("url", "ws://127.0.0.1:" + PORT);
        data.addProperty("port", PORT);
        data.addProperty("token", token);
        data.addProperty("pid", ProcessHandle.current().pid());
        data.addProperty("startedAt", System.currentTimeMillis());
        Path temporary = base.resolve("bridge.json.tmp");
        Files.writeString(temporary, GSON.toJson(data), StandardCharsets.UTF_8);
        restrictDescriptorPermissions(temporary);
        try { Files.move(temporary, descriptor, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException ignored) { Files.move(temporary, descriptor, StandardCopyOption.REPLACE_EXISTING); }
        restrictDescriptorPermissions(descriptor);
    }

    /** Restricts the transient bearer-token descriptor to the current OS user where supported. */
    private void restrictDescriptorPermissions(Path file) {
        try {
            AclFileAttributeView aclView = Files.getFileAttributeView(file, AclFileAttributeView.class);
            if (aclView != null) {
                var owner = Files.getOwner(file);
                AclEntry ownerEntry = AclEntry.newBuilder()
                        .setType(AclEntryType.ALLOW)
                        .setPrincipal(owner)
                        .setPermissions(java.util.EnumSet.allOf(AclEntryPermission.class))
                        .build();
                aclView.setAcl(java.util.List.of(ownerEntry));
                return;
            }
            try {
                Files.setPosixFilePermissions(file, java.util.EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
            } catch (UnsupportedOperationException ignored) { }
        } catch (IOException error) {
            TemplateMod.LOGGER.warn("Could not restrict permissions for Uranium discovery descriptor", error);
        }
    }

    private void removeDiscoveryDescriptor() {
        try {
            String localAppData = System.getenv("LOCALAPPDATA");
            Path base = (localAppData == null || localAppData.isBlank())
                    ? Path.of(System.getProperty("user.home"), ".uranium")
                    : Path.of(localAppData, "Uranium");
            Path descriptor = base.resolve("bridge.json");
            if (Files.exists(descriptor)) {
                JsonObject data = JsonParser.parseString(Files.readString(descriptor, StandardCharsets.UTF_8)).getAsJsonObject();
                if (token != null && token.equals(string(data, "token", ""))) Files.deleteIfExists(descriptor);
            }
            Files.deleteIfExists(base.resolve("bridge.json.tmp"));
        } catch (Exception ignored) { }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = server.accept();
                if (!socket.getInetAddress().isLoopbackAddress()) { socket.close(); continue; }
                if (isTemporarilyBlocked(socket.getInetAddress().getHostAddress())) { socket.close(); continue; }
                socket.setSoTimeout(15_000);
                clients.execute(() -> handle(socket));
            } catch (IOException error) {
                if (running) TemplateMod.LOGGER.warn("Local bridge accept failed", error);
            }
        }
    }

    private void handle(Socket socket) {
        Peer peer = null;
        try (socket) {
            var in = new BufferedInputStream(socket.getInputStream());
            var out = new BufferedOutputStream(socket.getOutputStream());
            String request = readHttpHeaders(in);
            String key = null;
            for (String line : request.split("\\r\\n")) if (line.toLowerCase().startsWith("sec-websocket-key:")) key = line.substring(line.indexOf(':') + 1).trim();
            if (key == null || !request.startsWith("GET ")) { writeHttpError(out, 400, "Bad Request"); return; }
            String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + WS_GUID).getBytes(StandardCharsets.US_ASCII)));
            String response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + accept + "\r\n\r\n";
            out.write(response.getBytes(StandardCharsets.US_ASCII)); out.flush();
            peer = new Peer(socket, in, out); peers.add(peer);
            boolean authenticated = false;
            while (running && !socket.isClosed()) {
                Frame frame = readFrame(in);
                if (frame == null) break;
                if (frame.opcode == 8) { peer.sendFrame(8, frame.payload); break; }
                if (frame.opcode == 9) { peer.sendFrame(10, frame.payload); continue; }
                if (frame.opcode != 1) continue;
                JsonObject message = JsonParser.parseString(new String(frame.payload, StandardCharsets.UTF_8)).getAsJsonObject();
                if (!authenticated) {
                    String supplied = string(message, "token", "");
                    if (!"auth".equals(string(message, "type", "")) || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
                        recordAuthFailure(socket.getInetAddress().getHostAddress());
                        peer.send(error(message, "unauthorized", "Authentication failed")); break;
                    }
                    authFailures.remove(socket.getInetAddress().getHostAddress());
                    authenticated = true; socket.setSoTimeout(0); peer.authenticated = true;
                    peer.send(ok(message, new JsonObject()));
                    continue;
                }
                dispatch(peer, message);
            }
        } catch (Exception error) {
            if (running) TemplateMod.LOGGER.debug("Local control peer disconnected: {}", error.toString());
        } finally { if (peer != null) peers.remove(peer); }
    }

    private boolean isTemporarilyBlocked(String address) {
        AuthFailureWindow window = authFailures.get(address);
        if (window == null) return false;
        long now = System.currentTimeMillis();
        if (window.blockedUntil > now) return true;
        if (window.windowStartedAt + 60_000L < now) authFailures.remove(address, window);
        return false;
    }

    private void recordAuthFailure(String address) {
        long now = System.currentTimeMillis();
        authFailures.compute(address, (key, current) -> {
            AuthFailureWindow window = current;
            if (window == null || window.windowStartedAt + 60_000L < now) window = new AuthFailureWindow(now);
            window.failures++;
            if (window.failures >= 5) window.blockedUntil = now + 60_000L;
            return window;
        });
    }

    private static final class AuthFailureWindow {
        private final long windowStartedAt;
        private volatile int failures;
        private volatile long blockedUntil;
        private AuthFailureWindow(long now) { this.windowStartedAt = now; }
    }

    private void dispatch(Peer peer, JsonObject request) {
        String type = string(request, "type", "");
        if ("ping".equals(type)) { JsonObject data = new JsonObject(); data.addProperty("pong", true); peer.send(ok(request, data)); return; }
        taskQueue.submit(() -> executeRequest(type, request)).orTimeout(10, TimeUnit.SECONDS)
                .whenComplete((response, failure) -> {
                    if (failure != null) peer.send(error(request, "client_timeout", "Minecraft client thread did not process the request in time"));
                    else peer.send(response);
                });
    }

    private JsonObject executeRequest(String type, JsonObject request) {
        JsonObject data = new JsonObject();
        switch (type) {
            case "get_state", "list_modules" -> {
                JsonArray modules = new JsonArray();
                for (ModuleDescriptor module : control.listModules()) {
                    JsonObject item = new JsonObject(); item.addProperty("id", module.id()); item.addProperty("name", module.name());
                    item.addProperty("description", module.description()); item.addProperty("category", module.category()); item.addProperty("enabled", module.enabled()); modules.add(item);
                }
                data.add("modules", modules);
            }
            case "get_settings" -> {
                String moduleId = string(request, "moduleId", ""); JsonArray settings = new JsonArray();
                for (SettingDescriptor setting : control.listSettings(moduleId)) settings.add(settingJson(setting));
                data.addProperty("moduleId", moduleId); data.add("settings", settings);
            }
            case "set_module" -> {
                String id = string(request, "moduleId", "");
                if (!request.has("enabled") || !request.get("enabled").isJsonPrimitive()) return error(request, "invalid_request", "enabled boolean is required");
                boolean changed = control.setEnabled(id, request.get("enabled").getAsBoolean());
                if (!changed) return error(request, "not_found_or_rejected", "Module was not found or state change failed");
                data.addProperty("moduleId", id); data.addProperty("enabled", request.get("enabled").getAsBoolean());
            }
            case "toggle_module" -> {
                String id = string(request, "moduleId", "");
                if (!control.toggle(id)) return error(request, "not_found_or_rejected", "Module was not found or toggle failed");
                data.addProperty("moduleId", id); control.describeModule(id).ifPresent(m -> data.addProperty("enabled", m.enabled()));
            }
            case "set_setting" -> {
                String moduleId = string(request, "moduleId", ""), settingId = string(request, "settingId", "");
                JsonElement value = request.get("value");
                if (value == null || !control.setSettingValue(moduleId, settingId, value)) return error(request, "not_found_or_rejected", "Setting was not found or value was rejected");
                if (ClientCore.getConfigManager() != null) ClientCore.getConfigManager().saveActiveProfile();
                data.addProperty("moduleId", moduleId); data.addProperty("settingId", settingId); data.add("value", value.deepCopy());
            }
            case "search_xray_blocks" -> {
                String query = string(request, "query", "");
                JsonArray blocks = new JsonArray();
                for (XrayBlockCatalog.Entry entry : XrayBlockCatalog.search(query).stream().limit(120).toList()) {
                    XrayBlockSelection.Style style = XrayBlockSelection.get(entry.id());
                    JsonObject block = new JsonObject();
                    block.addProperty("id", entry.id().toString());
                    block.addProperty("name", entry.displayName());
                    block.addProperty("visible", style.visible());
                    block.addProperty("argb", style.argb());
                    blocks.add(block);
                }
                data.add("blocks", blocks);
            }
            case "set_xray_block" -> {
                String blockId = string(request, "blockId", "");
                XrayBlockCatalog.Entry entry = XrayBlockCatalog.search("").stream()
                        .filter(candidate -> candidate.id().toString().equals(blockId)).findFirst().orElse(null);
                if (entry == null || !request.has("visible") || !request.get("visible").isJsonPrimitive()
                        || !request.getAsJsonPrimitive("visible").isBoolean())
                    return error(request, "invalid_request", "Valid blockId and visible boolean are required");
                XrayBlockSelection.Style old = XrayBlockSelection.get(entry.id());
                int color = request.has("argb") && request.get("argb").isJsonPrimitive()
                        ? request.get("argb").getAsInt() : old.argb();
                XrayBlockSelection.set(entry.id(), new XrayBlockSelection.Style(request.get("visible").getAsBoolean(), true, color));
                com.example.client.xray.XrayScanner.reset();
                if (ClientCore.getConfigManager() != null) ClientCore.getConfigManager().saveActiveProfile();
                data.addProperty("blockId", blockId);
                data.addProperty("visible", request.get("visible").getAsBoolean());
                data.addProperty("argb", color);
            }
            case "get_waypoints" -> {
                data.addProperty("serverLabel", WaypointManager.getServerLabel());
                data.addProperty("dimensionLabel", WaypointManager.getDimensionLabel());
                JsonArray waypoints = new JsonArray();
                for (WaypointManager.Waypoint waypoint : WaypointManager.getWaypoints()) waypoints.add(waypointJson(waypoint));
                data.add("waypoints", waypoints);
                WaypointManager.Waypoint selected = WaypointManager.getSelected();
                if (selected != null) data.addProperty("selectedId", selected.id());
            }
            case "add_waypoint" -> {
                String name = string(request, "name", "");
                WaypointManager.Waypoint waypoint = WaypointManager.addCurrent(name);
                if (waypoint == null) return error(request, "operation_rejected", "Cannot add waypoint: enter a world and keep the limit below 128.");
                data.add("waypoint", waypointJson(waypoint));
            }
            case "select_waypoint" -> {
                String waypointId = string(request, "waypointId", "");
                boolean exists = WaypointManager.getWaypoints().stream().anyMatch(point -> point.id().equals(waypointId));
                if (!exists) return error(request, "not_found", "Waypoint was not found");
                WaypointManager.select(waypointId);
                data.addProperty("selectedId", waypointId);
            }
            case "clear_waypoint_selection" -> {
                WaypointManager.clearSelection();
            }
            case "toggle_waypoint_visibility" -> {
                String waypointId = string(request, "waypointId", "");
                WaypointManager.Waypoint before = WaypointManager.getWaypoints().stream()
                        .filter(point -> point.id().equals(waypointId)).findFirst().orElse(null);
                if (before == null) return error(request, "not_found", "Waypoint was not found");
                WaypointManager.toggleVisibility(waypointId);
                WaypointManager.Waypoint after = WaypointManager.getWaypoints().stream()
                        .filter(point -> point.id().equals(waypointId)).findFirst().orElse(null);
                if (after == null) return error(request, "operation_failed", "Waypoint visibility could not be changed");
                data.add("waypoint", waypointJson(after));
            }
            case "delete_waypoint" -> {
                String waypointId = string(request, "waypointId", "");
                if (!WaypointManager.remove(waypointId)) return error(request, "not_found", "Waypoint was not found");
                WaypointManager.Waypoint selected = WaypointManager.getSelected();
                if (selected != null) data.addProperty("selectedId", selected.id());
                data.addProperty("deletedId", waypointId);
            }
            default -> { return error(request, "unknown_command", "Unknown command: " + type); }
        }
        return ok(request, data);
    }

    private static JsonObject waypointJson(WaypointManager.Waypoint waypoint) {
        JsonObject item = new JsonObject();
        item.addProperty("id", waypoint.id());
        item.addProperty("name", waypoint.name());
        item.addProperty("x", waypoint.x());
        item.addProperty("y", waypoint.y());
        item.addProperty("z", waypoint.z());
        item.addProperty("color", waypoint.color());
        item.addProperty("visible", waypoint.visible());
        return item;
    }

    private static JsonObject settingJson(SettingDescriptor setting) {
        JsonObject item = new JsonObject(); item.addProperty("id", setting.id()); item.addProperty("name", setting.name());
        item.addProperty("description", setting.description()); item.addProperty("type", setting.type());
        if (setting.value() != null) item.add("value", setting.value());
        if (setting.defaultValue() != null) item.add("defaultValue", setting.defaultValue());
        item.addProperty("available", setting.available()); if (setting.min() != null) item.addProperty("min", setting.min());
        if (setting.max() != null) item.addProperty("max", setting.max());
        JsonArray options = new JsonArray(); setting.options().forEach(options::add); item.add("options", options); return item;
    }

    @Override public void onControlEvent(ControlEvent event) {
        JsonObject data = new JsonObject(); data.addProperty("moduleId", event.moduleId());
        if (event.settingId() != null) data.addProperty("settingId", event.settingId());
        if (event.enabled() != null) data.addProperty("enabled", event.enabled());
        if (event.value() != null) data.add("value", event.value());
        JsonObject message = new JsonObject(); message.addProperty("type", "event");
        message.addProperty("event", event.type().name()); message.add("data", data);
        String json = GSON.toJson(message); for (Peer peer : peers) if (peer.authenticated) peer.sendText(json);
    }

    private static JsonObject ok(JsonObject request, JsonObject data) {
        JsonObject response = new JsonObject(); response.addProperty("type", "response");
        if (request.has("id")) response.add("id", request.get("id").deepCopy()); response.addProperty("ok", true); response.add("data", data); return response;
    }
    private static JsonObject error(JsonObject request, String code, String message) {
        JsonObject response = new JsonObject(); response.addProperty("type", "response");
        if (request.has("id")) response.add("id", request.get("id").deepCopy()); response.addProperty("ok", false);
        JsonObject error = new JsonObject(); error.addProperty("code", code); error.addProperty("message", message); response.add("error", error); return response;
    }
    private static String string(JsonObject object, String key, String fallback) { return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback; }

    private static String readHttpHeaders(BufferedInputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); int state = 0;
        while (bytes.size() < 16_384) { int b = in.read(); if (b < 0) throw new IOException("Unexpected end of HTTP headers"); bytes.write(b);
            state = switch (state) { case 0 -> b == 13 ? 1 : 0; case 1 -> b == 10 ? 2 : 0; case 2 -> b == 13 ? 3 : 0; case 3 -> b == 10 ? 4 : 0; default -> state; };
            if (state == 4) return bytes.toString(StandardCharsets.US_ASCII);
        }
        throw new IOException("HTTP headers too large");
    }
    private static void writeHttpError(BufferedOutputStream out, int code, String text) throws IOException {
        out.write(("HTTP/1.1 " + code + " " + text + "\r\nConnection: close\r\nContent-Length: 0\r\n\r\n").getBytes(StandardCharsets.US_ASCII)); out.flush();
    }
    private static Frame readFrame(BufferedInputStream in) throws IOException {
        int first = in.read(); if (first < 0) return null; int second = in.read(); if (second < 0) throw new IOException("Truncated frame");
        int opcode = first & 0x0F; boolean masked = (second & 0x80) != 0; long length = second & 0x7F;
        if (length == 126) length = ((long) readByte(in) << 8) | readByte(in);
        else if (length == 127) { length = 0; for (int i = 0; i < 8; i++) length = (length << 8) | readByte(in); }
        if (length < 0 || length > MAX_FRAME_BYTES) throw new IOException("Frame exceeds size limit");
        byte[] mask = masked ? in.readNBytes(4) : new byte[0]; if (masked && mask.length != 4) throw new IOException("Truncated mask");
        byte[] payload = in.readNBytes((int) length); if (payload.length != (int) length) throw new IOException("Truncated payload");
        if (masked) for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
        return new Frame(opcode, payload);
    }
    private static int readByte(BufferedInputStream in) throws IOException { int value = in.read(); if (value < 0) throw new IOException("Truncated frame"); return value; }
    private record Frame(int opcode, byte[] payload) { }

    private static final class Peer {
        private final Socket socket; private final BufferedInputStream in; private final BufferedOutputStream out;
        private volatile boolean authenticated;
        private Peer(Socket socket, BufferedInputStream in, BufferedOutputStream out) { this.socket = socket; this.in = in; this.out = out; }
        private synchronized void send(JsonObject message) { sendText(GSON.toJson(message)); }
        private synchronized void sendText(String text) { try { sendFrame(1, text.getBytes(StandardCharsets.UTF_8)); } catch (IOException ignored) { try { socket.close(); } catch (IOException ignoredAgain) { } } }
        private synchronized void sendFrame(int opcode, byte[] payload) throws IOException {
            out.write(0x80 | opcode); int length = payload.length;
            if (length < 126) out.write(length);
            else if (length <= 65535) { out.write(126); out.write((length >>> 8) & 255); out.write(length & 255); }
            else { out.write(127); for (int shift = 56; shift >= 0; shift -= 8) out.write((int) (((long) length >>> shift) & 255)); }
            out.write(payload); out.flush();
        }
    }

    @Override public synchronized void close() {
        running = false; removeDiscoveryDescriptor(); control.removeListener(this); for (Peer peer : peers) try { peer.socket.close(); } catch (IOException ignored) { }
        peers.clear(); if (server != null) try { server.close(); } catch (IOException ignored) { }
        clients.shutdownNow();
    }
}
