package dev.osmii.multikey.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.MultiKey;
import dev.osmii.multikey.api.KeySequence;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Reads and writes profiles and settings under {@code config/multikey/}. */
public final class ProfileStore {
    public static final int MAX_NAME_LENGTH = 48;
    private static final int FORMAT = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path root;
    private final Path profilesDir;

    public ProfileStore(Path root) {
        this.root = root;
        this.profilesDir = root.resolve("profiles");
    }

    /** The folder holding the profiles, created if missing. */
    public Path profilesFolder() {
        return createFolder(this.profilesDir);
    }

    /** The folder suggested for imports and exports, created if missing. */
    public Path exportsFolder() {
        return createFolder(this.root.resolve("exports"));
    }

    private static Path createFolder(Path dir) {
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            MultiKey.LOG.warn("Could not create {}", dir, e);
        }
        return dir;
    }

    public Settings loadSettings() {
        Path file = this.root.resolve("settings.json");
        Settings settings = null;
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                settings = GSON.fromJson(reader, Settings.class);
            } catch (IOException | RuntimeException e) {
                MultiKey.LOG.error("Failed to read {}, using defaults", file, e);
            }
        }
        if (settings == null) {
            settings = new Settings();
        }
        settings.sanitize();
        return settings;
    }

    public void saveSettings(Settings settings) {
        Path file = this.root.resolve("settings.json");
        try {
            writeAtomically(file, GSON.toJson(settings));
        } catch (IOException e) {
            MultiKey.LOG.error("Failed to write {}", file, e);
        }
    }

    public List<String> list() {
        if (!Files.isDirectory(this.profilesDir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(this.profilesDir)) {
            return files.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".json"))
                .map(p -> stripExtension(p.getFileName().toString()))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        } catch (IOException e) {
            MultiKey.LOG.error("Failed to list profiles", e);
            return List.of();
        }
    }

    public boolean exists(String name) {
        return Files.isRegularFile(this.fileOf(name));
    }

    public Profile load(String name) throws IOException {
        Path file = this.fileOf(name);
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return fromJson(name, JsonParser.parseReader(reader));
        } catch (RuntimeException e) {
            throw new IOException("Malformed profile " + file + ": " + e.getMessage(), e);
        }
    }

    public void save(Profile profile) throws IOException {
        writeAtomically(this.fileOf(profile.name()), GSON.toJson(toJson(profile)));
    }

    public void delete(String name) throws IOException {
        Files.deleteIfExists(this.fileOf(name));
    }

    /** Saves {@code source} under a usable form of {@code requested}; returns {@code source} itself if the name stays. */
    public Profile rename(Profile source, String requested) throws IOException {
        String target = sanitizeName(requested);
        if (target.equals(source.name())) {
            return source;
        }
        // On case-insensitive file systems a case-only rename names the profile's own file.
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

    public void export(Profile profile, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(target, GSON.toJson(toJson(profile)), StandardCharsets.UTF_8);
    }

    /**
     * Reads a profile from an exported MultiKey profile ({@code .json}) or a vanilla/NeoForge/Forge
     * {@code options.txt}. The profile gets a unique name but is not saved.
     */
    public Profile importFile(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        String content = Files.readString(file, StandardCharsets.UTF_8);
        Profile parsed;
        String baseName;
        if (fileName.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            parsed = fromOptionsTxt(content);
            baseName = "Imported";
        } else {
            JsonElement json;
            try {
                json = JsonParser.parseString(content);
            } catch (RuntimeException e) {
                throw new IOException("Not a valid JSON file: " + e.getMessage(), e);
            }
            parsed = fromJson(stripExtension(fileName), json);
            baseName = json.getAsJsonObject().has("name") ? json.getAsJsonObject().get("name").getAsString() : stripExtension(fileName);
        }
        return parsed.copy(this.uniqueName(baseName));
    }

    public String uniqueName(String base) {
        String name = sanitizeName(base);
        if (!this.exists(name)) {
            return name;
        }
        for (int i = 2; ; i++) {
            String candidate = name + " (" + i + ")";
            if (!this.exists(candidate)) {
                return candidate;
            }
        }
    }

    public static String sanitizeName(String name) {
        String cleaned = name.replaceAll("[^\\p{L}\\p{N} _\\-.()+]", "").replaceAll("\\s+", " ").trim();
        while (cleaned.startsWith(".")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.length() > MAX_NAME_LENGTH) {
            cleaned = cleaned.substring(0, MAX_NAME_LENGTH).trim();
        }
        return cleaned.isEmpty() ? "Profile" : cleaned;
    }

    private boolean isSameFile(String a, String b) throws IOException {
        return this.exists(a) && this.exists(b) && Files.isSameFile(this.fileOf(a), this.fileOf(b));
    }

    private Path fileOf(String name) {
        return this.profilesDir.resolve(sanitizeName(name) + ".json");
    }

    private static JsonObject toJson(Profile profile) {
        JsonObject root = new JsonObject();
        root.addProperty("multikey_profile", FORMAT);
        root.addProperty("name", profile.name());
        JsonObject bindings = new JsonObject();
        profile.overrides().entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach(entry -> {
                JsonArray array = new JsonArray();
                entry.getValue().forEach(sequence -> array.add(sequence.serialize()));
                bindings.add(entry.getKey(), array);
            });
        root.add("bindings", bindings);
        return root;
    }

    private static Profile fromJson(String name, JsonElement element) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("Expected a JSON object");
        }
        JsonObject root = element.getAsJsonObject();
        if (!root.has("bindings") || !root.get("bindings").isJsonObject()) {
            throw new IllegalArgumentException("Not a MultiKey profile (missing \"bindings\")");
        }
        int format = root.has("multikey_profile") ? root.get("multikey_profile").getAsInt() : FORMAT;
        if (format > FORMAT) {
            MultiKey.LOG.warn("Profile '{}' uses a newer format ({}); some bindings may not load", name, format);
        }
        return new Profile(name, parseBindings(root.getAsJsonObject("bindings"), "profile '" + name + "'"));
    }

    /** Parses a mod's {@code META-INF/multikey/defaults.json}: {@code {"defaults": {...}}}, or {@code "bindings"} like a profile. */
    static Map<String, List<KeySequence>> parseDefaults(Reader reader, String source) {
        JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
        JsonElement bindings = json.has("bindings") ? json.get("bindings") : json.get("defaults");
        if (bindings == null || !bindings.isJsonObject()) {
            throw new IllegalArgumentException("Missing \"defaults\" object");
        }
        return parseBindings(bindings.getAsJsonObject(), source);
    }

    /**
     * Parses a {@code mapping name -> [binding, ...]} object. A single string is accepted in place of the list. Invalid
     * bindings are skipped.
     */
    private static Map<String, List<KeySequence>> parseBindings(JsonObject bindings, String source) {
        Map<String, List<KeySequence>> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : bindings.entrySet()) {
            JsonElement value = entry.getValue();
            List<JsonElement> items = new ArrayList<>();
            if (value.isJsonArray()) {
                value.getAsJsonArray().forEach(items::add);
            } else {
                items.add(value);
            }
            List<KeySequence> sequences = new ArrayList<>();
            for (JsonElement item : items) {
                if (!item.isJsonPrimitive()) {
                    continue;
                }
                try {
                    KeySequence sequence = KeySequence.parse(item.getAsString());
                    if (!sequences.contains(sequence)) {
                        sequences.add(sequence);
                    }
                } catch (IllegalArgumentException e) {
                    MultiKey.LOG.warn("Ignoring invalid binding '{}' for {} in {}: {}", item.getAsString(), entry.getKey(), source, e.getMessage());
                }
            }
            result.put(entry.getKey(), List.copyOf(sequences));
        }
        return result;
    }

    /** Parses the {@code key_*} lines of an options.txt, including NeoForge/Forge key modifiers. */
    private static Profile fromOptionsTxt(String content) throws IOException {
        Profile profile = new Profile("Imported");
        for (String line : content.split("\\R")) {
            if (!line.startsWith("key_")) {
                continue;
            }
            String[] parts = line.substring(4).split(":");
            if (parts.length < 2) {
                continue;
            }
            InputConstants.Key key;
            try {
                key = InputConstants.getKey(parts[1]);
            } catch (RuntimeException e) {
                continue;
            }
            int mask = parts.length > 2 ? NativeKeys.modifierMask(parts[2]) : 0;
            profile.set(parts[0], NativeKeys.asBindings(key, mask));
        }
        if (profile.overrides().isEmpty()) {
            throw new IOException("No keybinds found in the file");
        }
        return profile;
    }

    private static void writeAtomically(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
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
