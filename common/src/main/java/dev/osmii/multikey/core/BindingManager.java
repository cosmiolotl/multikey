package dev.osmii.multikey.core;

import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.MultiKey;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.MultiKeyApi;
import dev.osmii.multikey.mixin.KeyMappingAccessor;
import dev.osmii.multikey.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Owns the active profile and resolves the bindings of every {@link KeyMapping}. Implementation of the public API. */
public final class BindingManager implements MultiKeyApi {
    public static final String DEFAULTS_RESOURCE = "META-INF/multikey/defaults.json";
    private static @Nullable BindingManager instance;

    private final ProfileStore store;
    private final Settings settings;
    private Profile profile;
    private boolean ready;
    private int applying;

    private final Map<String, List<KeySequence>> apiDefaults = new HashMap<>();
    private final Map<String, List<KeySequence>> resourceDefaults = new HashMap<>();
    private final Map<KeyMapping, List<KeySequence>> cache = new IdentityHashMap<>();
    private final List<TriggerListener> triggerListeners = new CopyOnWriteArrayList<>();
    private final List<ChangeListener> changeListeners = new CopyOnWriteArrayList<>();

    private BindingManager() {
        this.store = new ProfileStore(Platform.INSTANCE.configDir().resolve(MultiKey.MOD_ID));
        this.settings = this.store.loadSettings();
        this.profile = new Profile(this.settings.activeProfile);
    }

    public static BindingManager get() {
        if (instance == null) {
            instance = new BindingManager();
        }
        return instance;
    }

    /** True once the game has finished constructing and MultiKey has taken over keybind handling. */
    public static boolean isReady() {
        return instance != null && instance.ready;
    }

    /** Called once all key mappings exist and options.txt has been loaded. */
    public void init() {
        if (this.ready) {
            return;
        }
        this.loadResourceDefaults();
        List<String> profiles = this.store.list();
        Profile initial;
        if (profiles.isEmpty()) {
            initial = this.migrateFromVanilla();
            this.persist(initial);
            MultiKey.LOG.info("Created MultiKey profile '{}' from the existing keybinds", initial.name());
        } else {
            initial = this.loadOrEmpty(profiles.contains(this.settings.activeProfile) ? this.settings.activeProfile : profiles.getFirst());
        }
        this.ready = true;
        this.activate(initial);
        MultiKey.LOG.info("MultiKey ready on {} with profile '{}'", Platform.INSTANCE.loaderName(), this.profile.name());
    }

    public Settings settings() {
        return this.settings;
    }

    public void saveSettings() {
        this.store.saveSettings(this.settings);
    }

    public ProfileStore store() {
        return this.store;
    }

    public static Collection<KeyMapping> allMappings() {
        return KeyMappingAccessor.multikey$getAll().values();
    }

    @Override
    public List<KeySequence> getBindings(KeyMapping mapping) {
        if (!this.ready) {
            return nativeBindings(mapping);
        }
        List<KeySequence> cached = this.cache.get(mapping);
        if (cached == null) {
            List<KeySequence> override = this.profile.get(mapping.getName());
            cached = override != null ? override : this.getDefaultBindings(mapping);
            this.cache.put(mapping, cached);
        }
        return cached;
    }

    @Override
    public void setBindings(KeyMapping mapping, List<KeySequence> bindings) {
        if (!this.ready) {
            throw new IllegalStateException("MultiKey bindings cannot be changed before the game has finished loading");
        }
        List<KeySequence> unique = List.copyOf(new LinkedHashSet<>(bindings));
        if (unique.equals(this.getDefaultBindings(mapping))) {
            this.profile.clear(mapping.getName());
        } else {
            this.profile.set(mapping.getName(), unique);
        }
        this.persist(this.profile);
        this.cache.remove(mapping);
        this.mirror(mapping);
        KeyMapping.resetMapping();
        this.fireChanged(mapping);
    }

    @Override
    public void resetBindings(KeyMapping mapping) {
        this.setBindings(mapping, this.getDefaultBindings(mapping));
    }

    public void resetAll() {
        Profile cleared = new Profile(this.profile.name());
        this.persist(cleared);
        this.activate(cleared);
    }

    @Override
    public List<KeySequence> getDefaultBindings(KeyMapping mapping) {
        List<KeySequence> defaults = this.apiDefaults.get(mapping.getName());
        if (defaults == null) {
            defaults = this.resourceDefaults.get(mapping.getName());
        }
        if (defaults == null) {
            defaults = NativeKeys.asBindings(mapping.getDefaultKey(), Platform.INSTANCE.defaultModifierMask(mapping));
        }
        return defaults;
    }

    @Override
    public void registerDefaultBindings(String mappingName, List<KeySequence> defaults) {
        this.apiDefaults.put(mappingName, List.copyOf(new LinkedHashSet<>(defaults)));
        if (this.ready) {
            this.invalidateAndApply();
        }
    }

    public boolean isDefault(KeyMapping mapping) {
        return this.getBindings(mapping).equals(this.getDefaultBindings(mapping));
    }

    @Override
    public Component getBindingsDisplayName(KeyMapping mapping) {
        return BindingNames.all(mapping);
    }

    /**
     * Another mod (or vanilla code) called {@link KeyMapping#setKey}: treat it as rebinding the primary binding and
     * keep any additional bindings.
     */
    public void onExternalRebind(KeyMapping mapping, InputConstants.Key key, int modifierMask) {
        if (!this.ready || this.applying > 0) {
            return;
        }
        List<KeySequence> bindings = new ArrayList<>(this.getBindings(mapping));
        List<KeySequence> replacement = NativeKeys.asBindings(key, modifierMask);
        if (!bindings.isEmpty() && !replacement.contains(bindings.getFirst())) {
            bindings.removeFirst();
        }
        for (KeySequence sequence : replacement) {
            bindings.remove(sequence);
            bindings.addFirst(sequence);
        }
        this.setBindings(mapping, bindings);
    }

    /**
     * Writes the final key of the primary binding into the vanilla key field. MultiKey itself does not need this, but
     * mods polling {@code InputConstants.isKeyDown(window, mapping.getKey())} and options.txt stay sensible.
     */
    private void mirror(KeyMapping mapping) {
        List<KeySequence> bindings = this.getBindings(mapping);
        InputConstants.Key primary = bindings.isEmpty() ? InputConstants.UNKNOWN : bindings.getFirst().last().key();
        if (!primary.equals(KeyMappingAccess.of(mapping).multikey$getVanillaKey()) || Platform.INSTANCE.nativeModifierMask(mapping) != 0) {
            this.applying++;
            try {
                Platform.INSTANCE.setNativeKey(mapping, primary);
            } finally {
                this.applying--;
            }
        }
    }

    private void invalidateAndApply() {
        this.cache.clear();
        for (KeyMapping mapping : List.copyOf(allMappings())) {
            this.mirror(mapping);
        }
        KeyMapping.resetMapping();
        this.fireChanged(null);
    }

    private static List<KeySequence> nativeBindings(KeyMapping mapping) {
        return NativeKeys.asBindings(KeyMappingAccess.of(mapping).multikey$getVanillaKey(), Platform.INSTANCE.nativeModifierMask(mapping));
    }

    /** The first profile is built from the current vanilla (and NeoForge/Forge modifier) binds. */
    private Profile migrateFromVanilla() {
        Profile migrated = new Profile(Profile.DEFAULT_NAME);
        for (KeyMapping mapping : allMappings()) {
            List<KeySequence> current = nativeBindings(mapping);
            if (!current.equals(this.getDefaultBindings(mapping))) {
                migrated.set(mapping.getName(), current);
            }
        }
        return migrated;
    }

    private void loadResourceDefaults() {
        for (Supplier<InputStream> resource : Platform.INSTANCE.findModResources(DEFAULTS_RESOURCE)) {
            try (InputStream stream = resource.get(); Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                ProfileStore.parseDefaults(reader, DEFAULTS_RESOURCE).forEach(this.resourceDefaults::putIfAbsent);
            } catch (IOException | RuntimeException e) {
                MultiKey.LOG.error("Failed to read a {} file", DEFAULTS_RESOURCE, e);
            }
        }
        if (!this.resourceDefaults.isEmpty()) {
            MultiKey.LOG.info("Loaded default bindings for {} key mappings from mod resources", this.resourceDefaults.size());
        }
    }

    @Override
    public String getActiveProfile() {
        return this.profile.name();
    }

    @Override
    public List<String> getProfiles() {
        List<String> names = new ArrayList<>(this.store.list());
        if (!names.contains(this.profile.name())) {
            names.add(this.profile.name());
            names.sort(String.CASE_INSENSITIVE_ORDER);
        }
        return names;
    }

    @Override
    public boolean switchProfile(String name) {
        if (!this.store.exists(name)) {
            return false;
        }
        try {
            this.activate(this.store.load(name));
            return true;
        } catch (IOException e) {
            MultiKey.LOG.error("Failed to load profile '{}'", name, e);
            return false;
        }
    }

    public String cycleProfile() {
        List<String> names = this.getProfiles();
        int index = names.indexOf(this.profile.name());
        this.switchProfile(names.get((index + 1) % names.size()));
        return this.profile.name();
    }

    /**
     * Creates a profile, optionally copying an existing one, switches to it and returns its final name.
     *
     * @param copyFrom name of the profile to copy, or {@code null} for an empty profile (all defaults)
     */
    public String createProfile(String name, @Nullable String copyFrom) throws IOException {
        String unique = this.store.uniqueName(name);
        Profile created = copyFrom == null ? new Profile(unique) : this.profileNamed(copyFrom).copy(unique);
        this.store.save(created);
        this.activate(created);
        return unique;
    }

    public String renameProfile(String from, String to) throws IOException {
        Profile source = this.profileNamed(from);
        Profile renamed = this.store.rename(source, to);
        if (source == this.profile && renamed != source) {
            this.activate(renamed);
        }
        return renamed.name();
    }

    public void deleteProfile(String name) throws IOException {
        this.store.delete(name);
        if (this.profile.name().equals(name)) {
            List<String> remaining = this.store.list();
            if (remaining.isEmpty()) {
                Profile fresh = new Profile(Profile.DEFAULT_NAME);
                this.store.save(fresh);
                this.activate(fresh);
            } else {
                this.switchProfile(remaining.getFirst());
            }
        }
    }

    public String importProfile(Path file) throws IOException {
        Profile imported = this.store.importFile(file);
        this.store.save(imported);
        this.activate(imported);
        return imported.name();
    }

    public void exportProfile(String name, Path target) throws IOException {
        this.store.export(this.profileNamed(name), target);
    }

    private Profile profileNamed(String name) throws IOException {
        return name.equals(this.profile.name()) ? this.profile : this.store.load(name);
    }

    private void activate(Profile next) {
        this.profile = next;
        this.settings.activeProfile = next.name();
        this.saveSettings();
        InputEngine.get().reset();
        this.invalidateAndApply();
    }

    private void persist(Profile profile) {
        try {
            this.store.save(profile);
        } catch (IOException e) {
            MultiKey.LOG.error("Failed to save profile '{}'", profile.name(), e);
        }
    }

    private Profile loadOrEmpty(String name) {
        try {
            return this.store.load(name);
        } catch (IOException e) {
            MultiKey.LOG.error("Failed to load profile '{}', starting with an empty profile", name, e);
            return new Profile(name);
        }
    }

    @Override
    public List<KeyStroke> getPendingChord() {
        return InputEngine.get().pendingChord();
    }

    @Override
    public void addTriggerListener(TriggerListener listener) {
        this.triggerListeners.add(listener);
    }

    @Override
    public void removeTriggerListener(TriggerListener listener) {
        this.triggerListeners.remove(listener);
    }

    @Override
    public void addChangeListener(ChangeListener listener) {
        this.changeListeners.add(listener);
    }

    @Override
    public void removeChangeListener(ChangeListener listener) {
        this.changeListeners.remove(listener);
    }

    void fireTriggered(KeyMapping mapping, KeySequence binding) {
        for (TriggerListener listener : this.triggerListeners) {
            try {
                listener.onTriggered(mapping, binding);
            } catch (RuntimeException e) {
                MultiKey.LOG.error("MultiKey trigger listener failed", e);
            }
        }
    }

    private void fireChanged(@Nullable KeyMapping mapping) {
        InputEngine.get().onBindingsChanged();
        for (ChangeListener listener : this.changeListeners) {
            try {
                listener.onBindingsChanged(mapping);
            } catch (RuntimeException e) {
                MultiKey.LOG.error("MultiKey change listener failed", e);
            }
        }
    }
}
