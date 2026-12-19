package com.example.client.config;

import com.example.TemplateMod;
import com.example.client.core.ClientCore;
import com.example.client.event.ClientTickEvent;
import com.example.client.event.EventBus;
import com.example.client.module.Module;
import com.example.client.module.ModuleManager;
import com.example.client.setting.Setting;
import com.example.client.xray.XrayBlockSelection;
import net.minecraft.resources.Identifier;
import com.google.gson.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Persistent, forward-compatible client profile storage. */
public final class ConfigManager {
    private static final Pattern PROFILE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final ModuleManager modules;
    private final EventBus bus;
    private final Path directory;
    private final Path legacyDirectory;
    private String activeProfile = "default";
    private JsonObject preserved = new JsonObject();
    private String snapshot;
    private boolean initialized, closed;

    public ConfigManager(ModuleManager modules, EventBus bus) {
        this.modules = Objects.requireNonNull(modules);
        this.bus = Objects.requireNonNull(bus);
        Path configRoot = FabricLoader.getInstance().getConfigDir();
        this.directory = configRoot.resolve("uranium-client").resolve("profiles");
        this.legacyDirectory = configRoot.resolve("template-mod").resolve("profiles");
    }

    public synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        try {
            migrateLegacyProfiles();
            Files.createDirectories(directory);
        }
        catch (IOException e) { TemplateMod.LOGGER.error("Cannot create config directory {}", directory, e); }
        readActiveProfile();
        if (!Files.exists(profilePath("default"))) writeJson(profilePath("default"), emptyModel());
        if (!Files.exists(profilePath(activeProfile))) {
            activeProfile = "default";
            if (!saveActiveProfileSelection(activeProfile)) {
                TemplateMod.LOGGER.warn("Could not persist the fallback active profile selection");
            }
        }
        loadProfile(activeProfile);
        bus.register(this, ClientTickEvent.class, event -> saveIfChanged());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
        snapshot = serializeModel().toString();
    }

    public synchronized String getActiveProfile() { return activeProfile; }
    public synchronized List<String> listProfiles() {
        TreeSet<String> names = new TreeSet<>(); names.add("default");
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.json")) {
            for (Path file : files) {
                String n = file.getFileName().toString(); n = n.substring(0, n.length()-5);
                if (!n.equals("active-profile") && PROFILE_NAME.matcher(n).matches()) names.add(n);
            }
        } catch (IOException e) { TemplateMod.LOGGER.error("Cannot list profiles in {}", directory, e); }
        return List.copyOf(names);
    }
    public synchronized void createProfile(String name) {
        validateName(name); Path file = profilePath(name);
        if (Files.exists(file)) throw new IllegalArgumentException("Profile already exists: " + name);
        if (!writeJson(file, serializeModel())) {
            throw new IllegalStateException("Could not create profile: " + name);
        }
    }
    public synchronized void activateProfile(String name) {
        validateName(name);
        if (!Files.isRegularFile(profilePath(name))) throw new IllegalArgumentException("Profile does not exist: " + name);
        saveActiveProfile();
        // Persist the selection before changing in-memory state. If disk writing fails,
        // the currently active profile remains unchanged.
        if (!saveActiveProfileSelection(name)) {
            throw new IllegalStateException("Could not activate profile: failed to save active profile selection");
        }
        activeProfile = name;
        loadProfile(name);
        snapshot = serializeModel().toString();
    }
    public synchronized void deleteProfile(String name) {
        validateName(name); if (name.equals("default")) throw new IllegalArgumentException("The default profile cannot be deleted");
        if (name.equals(activeProfile)) activateProfile("default");
        try { Files.deleteIfExists(profilePath(name)); } catch (IOException e) { TemplateMod.LOGGER.error("Cannot delete profile {}", name, e); }
    }
    public synchronized void saveActiveProfile() {
        if (!initialized || closed) return;
        JsonObject model = serializeModel(); mergeUnknown(model);
        if (writeJson(profilePath(activeProfile), model)) snapshot = model.toString();
    }
    public synchronized void close() {
        if (closed) return; saveActiveProfile(); closed = true; bus.unregister(this);
    }

    private synchronized void saveIfChanged() {
        if (closed) return;
        JsonObject model = serializeModel(); mergeUnknown(model); String now = model.toString();
        if (!now.equals(snapshot) && writeJson(profilePath(activeProfile), model)) snapshot = now;
    }
    /**
     * Copies profiles from the former template-mod directory into uranium-client.
     * Existing files in the new location always win; the legacy files are retained
     * as a backup and are never deleted by this migration.
     */
    private void migrateLegacyProfiles() {
        if (!Files.isDirectory(legacyDirectory)) return;
        try {
            Files.createDirectories(directory);
            int copied = 0;
            try (DirectoryStream<Path> files = Files.newDirectoryStream(legacyDirectory)) {
                for (Path legacyFile : files) {
                    if (!Files.isRegularFile(legacyFile)) continue;
                    Path target = directory.resolve(legacyFile.getFileName());
                    if (!Files.exists(target)) {
                        Files.copy(legacyFile, target, StandardCopyOption.COPY_ATTRIBUTES);
                        copied++;
                    }
                }
            }
            if (copied > 0) {
                TemplateMod.LOGGER.info("Migrated {} legacy Uranium profile file(s) to {}", copied, directory);
            }
        } catch (IOException e) {
            TemplateMod.LOGGER.warn("Could not migrate legacy profiles from {} to {}", legacyDirectory, directory, e);
        }
    }
    private void readActiveProfile() {
        Path file = directory.resolve("active-profile.json"); if (!Files.exists(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file));
            if (!root.isJsonObject() || !root.getAsJsonObject().has("profile")) throw new JsonParseException("Expected profile name");
            String name = root.getAsJsonObject().get("profile").getAsString(); validateName(name); activeProfile = name;
        } catch (Exception e) { quarantine(file, e); activeProfile = "default"; }
    }
    private void loadProfile(String name) {
        Path file = profilePath(name); JsonObject model = emptyModel();
        if (Files.exists(file)) try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file));
            if (!parsed.isJsonObject()) throw new JsonParseException("Expected JSON object");
            model = parsed.getAsJsonObject();
            if (!model.has("schemaVersion") || !model.get("schemaVersion").isJsonPrimitive() || !model.getAsJsonPrimitive("schemaVersion").isNumber()) throw new JsonParseException("Missing schemaVersion");
            int version = model.get("schemaVersion").getAsInt();
            if ((version != 1 && version != 2) || model.get("schemaVersion").getAsDouble() != version) throw new JsonParseException("Unsupported schemaVersion: " + version);
        } catch (Exception e) { quarantine(file, e); model = emptyModel(); }
        preserved = model.deepCopy();
        loadXrayBlocks(model.get("xrayBlocks"));
        JsonObject moduleData = objectOrEmpty(model.get("modules"));
        for (Module module : modules.getModules()) {
            boolean shouldEnable = false;
            try { modules.disable(module.getId()); } catch (RuntimeException | Error e) { TemplateMod.LOGGER.error("Cannot disable module {} while loading profile", module.getId(), e); }
            for (Setting<?> setting : module.getSettings()) try { setting.reset(); } catch (RuntimeException | Error e) { TemplateMod.LOGGER.error("Cannot reset setting {} for module {}", setting.getName(), module.getId(), e); }
            JsonObject entry = objectOrEmpty(moduleData.get(module.getId())); JsonObject settings = objectOrEmpty(entry.get("settings"));
            for (Setting<?> setting : module.getSettings()) {
                // Schema v1 used display names; schema v2 uses stable IDs.
                JsonElement stored = settings.has(setting.getId()) ? settings.get(setting.getId()) : settings.get(setting.getName());
                if (stored != null) try { setting.deserialize(stored); }
                catch (RuntimeException e) { TemplateMod.LOGGER.warn("Invalid setting {} ({}) for module {}: {}", setting.getName(), setting.getId(), module.getId(), e.getMessage()); }
            }
            if (entry.has("enabled") && entry.get("enabled").isJsonPrimitive() && entry.getAsJsonPrimitive("enabled").isBoolean()) shouldEnable = entry.get("enabled").getAsBoolean();
            else if (entry.has("enabled")) TemplateMod.LOGGER.warn("Invalid enabled value for module {}", module.getId());
            if (shouldEnable) try { modules.enable(module.getId()); } catch (RuntimeException | Error e) { TemplateMod.LOGGER.error("Cannot enable module {} while loading profile", module.getId(), e); }
        }
    }
    private JsonObject serializeModel() {
        JsonObject root = new JsonObject(); root.addProperty("schemaVersion", 2); JsonObject data = new JsonObject();
        for (Module module : modules.getModules()) {
            JsonObject entry = new JsonObject(); entry.addProperty("enabled", module.isEnabled()); JsonObject settings = new JsonObject();
            for (Setting<?> setting : module.getSettings()) settings.add(setting.getId(), setting.serialize());
            entry.add("settings", settings); data.add(module.getId(), entry);
        }
        root.add("modules", data);
        JsonObject xrayBlocks = new JsonObject();
        for (Map.Entry<Identifier, XrayBlockSelection.Style> entry : XrayBlockSelection.snapshot().entrySet()) {
            JsonObject style = new JsonObject();
            style.addProperty("visible", entry.getValue().visible());
            style.addProperty("outline", entry.getValue().outline());
            style.addProperty("argb", entry.getValue().argb());
            xrayBlocks.add(entry.getKey().toString(), style);
        }
        root.add("xrayBlocks", xrayBlocks);
        return root;
    }
    private void mergeUnknown(JsonObject model) {
        for (Map.Entry<String, JsonElement> e : preserved.entrySet()) if (!e.getKey().equals("schemaVersion") && !e.getKey().equals("modules") && !model.has(e.getKey())) model.add(e.getKey(), e.getValue().deepCopy());
        JsonObject current = model.getAsJsonObject("modules"), old = objectOrEmpty(preserved.get("modules"));
        for (Map.Entry<String, JsonElement> e : old.entrySet()) if (!current.has(e.getKey())) current.add(e.getKey(), e.getValue().deepCopy());
        for (Module module : modules.getModules()) {
            JsonObject oldEntry = objectOrEmpty(old.get(module.getId())), newEntry = current.getAsJsonObject(module.getId());
            JsonObject oldSettings = objectOrEmpty(oldEntry.get("settings")), newSettings = newEntry.getAsJsonObject("settings");
            for (Map.Entry<String, JsonElement> e : oldSettings.entrySet()) {
                boolean legacyAlias = false;
                for (Setting<?> setting : module.getSettings()) if (setting.getName().equals(e.getKey()) && newSettings.has(setting.getId())) { legacyAlias = true; break; }
                if (!legacyAlias && !newSettings.has(e.getKey())) newSettings.add(e.getKey(), e.getValue().deepCopy());
            }
        }
    }

    private void loadXrayBlocks(JsonElement element) {
        Map<Identifier, XrayBlockSelection.Style> styles = new LinkedHashMap<>();
        JsonObject object = objectOrEmpty(element);
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            try {
                Identifier id = Identifier.parse(entry.getKey());
                JsonObject value = entry.getValue().getAsJsonObject();
                boolean visible = value.has("visible") && value.get("visible").getAsBoolean();
                boolean outline = !value.has("outline") || value.get("outline").getAsBoolean();
                int argb = value.has("argb") ? value.get("argb").getAsInt() : 0xFF55AAFF;
                styles.put(id, new XrayBlockSelection.Style(visible, outline, argb));
            } catch (RuntimeException invalid) {
                TemplateMod.LOGGER.warn("Ignoring invalid Xray block selection {}", entry.getKey());
            }
        }
        XrayBlockSelection.replaceAll(styles);
    }

    private JsonObject emptyModel() { JsonObject root = new JsonObject(); root.addProperty("schemaVersion", 2); root.add("modules", new JsonObject()); return root; }
    private static JsonObject objectOrEmpty(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }
    private Path profilePath(String name) { return directory.resolve(name + ".json"); }
    private boolean saveActiveProfileSelection(String profile) {
        JsonObject json = new JsonObject();
        json.addProperty("profile", profile);
        return writeJson(directory.resolve("active-profile.json"), json);
    }
    private static void validateName(String name) { if (name == null || !PROFILE_NAME.matcher(name).matches()) throw new IllegalArgumentException("Profile name must match [A-Za-z0-9_-]{1,32}"); }
    private void quarantine(Path file, Exception error) {
        TemplateMod.LOGGER.error("Invalid config file {}; moving it aside: {}", file, error.getMessage(), error);
        try { Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis()), StandardCopyOption.REPLACE_EXISTING); }
        catch (IOException moveError) { TemplateMod.LOGGER.error("Cannot preserve corrupt config file {}", file, moveError); }
    }
    private static boolean writeJson(Path file, JsonObject json) {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent()); Files.writeString(temp, GSON.toJson(json), java.nio.charset.StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (IOException e) { TemplateMod.LOGGER.error("Cannot write config file {}", file, e); try { Files.deleteIfExists(temp); } catch (IOException cleanupError) { TemplateMod.LOGGER.warn("Cannot remove temporary config file {}", temp, cleanupError); } return false; }
    }
}
