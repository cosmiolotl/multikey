package dev.osmii.multikey.core;

import static dev.osmii.multikey.core.BindingManager.LOG;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.platform.Platform;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class ProfileStore {
    public static final int MAX_NAME_LENGTH = 48;
    static final String DEFAULT_PROFILE = "Default";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path root;

    public record Profile(String name, Map<String, List<KeySequence>> overrides) {
        Profile(String name) {
            this(name, new LinkedHashMap<>());
        }

        Profile copy(String newName) {
            return new Profile(newName, new LinkedHashMap<>(this.overrides));
        }
    }

    public static final class Settings {
        public String activeProfile = DEFAULT_PROFILE;
        public int chordTimeoutMs = 2000;
        public boolean showChordHint = true;
        public Set<String> collapsedCategories = new LinkedHashSet<>();
    }

    ProfileStore(Path root) {
        this.root = root;
    }

    public Path folder(String name) {
        Path dir = this.root.resolve(name);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOG.warn("Could not create {}", dir, e);
        }
        return dir;
    }

    Settings loadSettings() {
        Path file = this.root.resolve("settings.json");
        Settings settings = null;
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                settings = GSON.fromJson(reader, Settings.class);
            } catch (IOException | RuntimeException e) {
                LOG.error("Failed to read {}, using defaults", file, e);
            }
        }
        if (settings == null) {
            settings = new Settings();
        }
        if (settings.activeProfile == null || settings.activeProfile.isBlank()) {
            settings.activeProfile = DEFAULT_PROFILE;
        }
        if (settings.collapsedCategories == null) {
            settings.collapsedCategories = new LinkedHashSet<>();
        }
        settings.chordTimeoutMs = Math.max(settings.chordTimeoutMs, 200);
        return settings;
    }

    void saveSettings(Settings settings) {
        try {
            writeAtomically(this.root.resolve("settings.json"), GSON.toJson(settings));
        } catch (IOException e) {
            LOG.error("Failed to write MultiKey settings", e);
        }
    }

    List<String> list() {
        Path dir = this.root.resolve("profiles");
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json"))
                .map(p -> stripExtension(p.getFileName().toString()))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        } catch (IOException e) {
            LOG.error("Failed to list profiles", e);
            return List.of();
        }
    }

    boolean exists(String name) {
        return Files.isRegularFile(this.fileOf(name));
    }

    Profile load(String name) throws IOException {
        Path file = this.fileOf(name);
        try (Reader reader = Files.newBufferedReader(file)) {
            return new Profile(name, parseBindings(JsonParser.parseReader(reader), "profile '" + name + "'"));
        } catch (RuntimeException e) {
            throw new IOException("Malformed profile " + file + ": " + e.getMessage(), e);
        }
    }

    void save(Profile profile) throws IOException {
        save(profile, this.fileOf(profile.name()));
    }

    static void save(Profile profile, Path file) throws IOException {
        JsonObject json = new JsonObject();
        json.addProperty("multikey_profile", 1);
        json.addProperty("name", profile.name());
        JsonObject bindings = new JsonObject();
        profile.overrides().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            JsonArray array = new JsonArray();
            entry.getValue().forEach(sequence -> array.add(sequence.serialize()));
            bindings.add(entry.getKey(), array);
        });
        json.add("bindings", bindings);
        writeAtomically(file, GSON.toJson(json));
    }

    void delete(String name) throws IOException {
        Files.deleteIfExists(this.fileOf(name));
    }

    Profile rename(Profile source, String requested) throws IOException {
        String target = sanitizeName(requested);
        if (target.equals(source.name())) {
            return source;
        }
        if (!this.isSameFile(source.name(), target)) {
            target = this.uniqueName(target);
        }
        Profile renamed = source.copy(target);
        boolean sameFile = this.isSameFile(source.name(), target);
        this.save(renamed);
        if (!sameFile) {
            this.delete(source.name());
        }
        return renamed;
    }

    Profile importFile(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        String content = Files.readString(file);
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            return fromOptionsTxt(content).copy(this.uniqueName("Imported"));
        }
        JsonElement json;
        try {
            json = JsonParser.parseString(content);
        } catch (RuntimeException e) {
            throw new IOException("Not a valid JSON file: " + e.getMessage(), e);
        }
        Profile parsed = new Profile(stripExtension(fileName), parseBindings(json, fileName));
        JsonElement name = json.getAsJsonObject().get("name");
        return parsed.copy(this.uniqueName(name != null ? name.getAsString() : parsed.name()));
    }

    String uniqueName(String base) {
        String name = sanitizeName(base);
        String candidate = name;
        for (int i = 2; this.exists(candidate); i++) {
            candidate = name + " (" + i + ")";
        }
        return candidate;
    }

    private static String sanitizeName(String name) {
        String cleaned = name.replaceAll("[^\\p{L}\\p{N} _\\-.()+]", "").replaceAll("\\s+", " ").trim().replaceFirst("^\\.+", "");
        if (cleaned.length() > MAX_NAME_LENGTH) {
            cleaned = cleaned.substring(0, MAX_NAME_LENGTH).trim();
        }
        return cleaned.isEmpty() ? "Profile" : cleaned;
    }

    private boolean isSameFile(String a, String b) throws IOException {
        return this.exists(a) && this.exists(b) && Files.isSameFile(this.fileOf(a), this.fileOf(b));
    }

    private Path fileOf(String name) {
        return this.root.resolve("profiles").resolve(sanitizeName(name) + ".json");
    }

    static Map<String, List<KeySequence>> parseBindings(JsonElement json, String source) {
        JsonObject root = json.getAsJsonObject();
        if (!((root.has("bindings") ? root.get("bindings") : root.get("defaults")) instanceof JsonObject bindings)) {
            throw new IllegalArgumentException("Not a MultiKey profile (missing \"bindings\")");
        }
        Map<String, List<KeySequence>> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : bindings.entrySet()) {
            JsonElement value = entry.getValue();
            Set<KeySequence> sequences = new LinkedHashSet<>();
            for (JsonElement item : value.isJsonArray() ? value.getAsJsonArray() : List.of(value)) {
                if (item.isJsonPrimitive()) {
                    try {
                        sequences.add(KeySequence.parse(item.getAsString()));
                    } catch (IllegalArgumentException e) {
                        LOG.warn("Ignoring invalid binding '{}' for {} in {}: {}", item.getAsString(), entry.getKey(), source, e.getMessage());
                    }
                }
            }
            result.put(entry.getKey(), List.copyOf(sequences));
        }
        return result;
    }

    private static Profile fromOptionsTxt(String content) throws IOException {
        Profile profile = new Profile("Imported");
        for (String line : content.split("\\R")) {
            String[] parts = line.split(":");
            if (line.startsWith("key_") && parts.length >= 2) {
                try {
                    InputConstants.Key key = InputConstants.getKey(parts[1]);
                    profile.overrides().put(parts[0].substring(4), BindingManager.nativeBindings(key, parts.length > 2 ? Platform.modifierMask(parts[2]) : 0));
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (profile.overrides().isEmpty()) {
            throw new IOException("No keybinds found in the file");
        }
        return profile;
    }

    private static void writeAtomically(Path file, String content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, content);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
