package dev.osmii.multikey.core;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import dev.osmii.multikey.api.KeySequence;
import dev.osmii.multikey.api.KeyStroke;
import dev.osmii.multikey.api.MultiKeyApi;
import dev.osmii.multikey.core.ProfileStore.Profile;
import dev.osmii.multikey.mixin.KeyMappingAccessor;
import dev.osmii.multikey.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BindingManager implements MultiKeyApi {
    public static final Logger LOG = LoggerFactory.getLogger("MultiKey");
    public static final KeyMapping NEXT_PROFILE = new KeyMapping(
        "key.multikey.next_profile", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);
    private static final String DEFAULTS_RESOURCE = "META-INF/multikey/defaults.json";
    private static @Nullable BindingManager instance;

    public final ProfileStore store = new ProfileStore(Platform.INSTANCE.configDir().resolve("multikey"));
    public final ProfileStore.Settings settings = this.store.loadSettings();
    private Profile profile = new Profile(this.settings.activeProfile);
    private boolean ready;
    private int applying;

    private final Map<String, List<KeySequence>> apiDefaults = new HashMap<>();
    private final Map<String, List<KeySequence>> resourceDefaults = new HashMap<>();
    private final Map<KeyMapping, List<KeySequence>> cache = new IdentityHashMap<>();
    private final List<TriggerListener> triggerListeners = new CopyOnWriteArrayList<>();
    private final List<ChangeListener> changeListeners = new CopyOnWriteArrayList<>();

    public static BindingManager get() {
        if (instance == null) {
            instance = new BindingManager();
        }
        return instance;
    }

    public static boolean isReady() {
        return instance != null && instance.ready;
    }

    public void init() {
        for (Callable<InputStream> resource : Platform.INSTANCE.findModResources(DEFAULTS_RESOURCE)) {
            try (Reader reader = new InputStreamReader(resource.call())) {
                ProfileStore.parseBindings(JsonParser.parseReader(reader), DEFAULTS_RESOURCE).forEach(this.resourceDefaults::putIfAbsent);
            } catch (Exception e) {
                LOG.error("Failed to read a {} file", DEFAULTS_RESOURCE, e);
            }
        }
        List<String> profiles = this.store.list();
        Profile initial;
        if (profiles.isEmpty()) {
            initial = new Profile(ProfileStore.DEFAULT_PROFILE);
            for (KeyMapping mapping : allMappings()) {
                List<KeySequence> current = nativeBindings(mapping);
                if (!current.equals(this.getDefaultBindings(mapping))) {
                    initial.overrides().put(mapping.getName(), current);
                }
            }
            this.persist(initial);
        } else {
            String name = profiles.contains(this.settings.activeProfile) ? this.settings.activeProfile : profiles.getFirst();
            try {
                initial = this.store.load(name);
            } catch (IOException e) {
                LOG.error("Failed to load profile '{}', starting with an empty profile", name, e);
                initial = new Profile(name);
            }
        }
        this.ready = true;
        this.activate(initial);
    }

    public void saveSettings() {
        this.store.saveSettings(this.settings);
    }

    public static Collection<KeyMapping> allMappings() {
        return KeyMappingAccessor.multikey$getAll().values();
    }

    @Override
    public List<KeySequence> getBindings(KeyMapping mapping) {
        if (!this.ready) {
            return nativeBindings(mapping);
        }
        return this.cache.computeIfAbsent(mapping, m -> {
            List<KeySequence> override = this.profile.overrides().get(m.getName());
            return override != null ? override : this.getDefaultBindings(m);
        });
    }

    @Override
    public void setBindings(KeyMapping mapping, List<KeySequence> bindings) {
        if (!this.ready) {
            throw new IllegalStateException("MultiKey bindings cannot be changed before the game has finished loading");
        }
        List<KeySequence> unique = List.copyOf(new LinkedHashSet<>(bindings));
        if (unique.equals(this.getDefaultBindings(mapping))) {
            this.profile.overrides().remove(mapping.getName());
        } else {
            this.profile.overrides().put(mapping.getName(), unique);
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
        List<KeySequence> defaults = this.apiDefaults.getOrDefault(mapping.getName(), this.resourceDefaults.get(mapping.getName()));
        return defaults != null ? defaults : nativeBindings(mapping.getDefaultKey(), Platform.INSTANCE.defaultModifierMask(mapping));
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
        return displayName(mapping);
    }

    public void onExternalRebind(KeyMapping mapping, InputConstants.Key key, int modifierMask) {
        if (!this.ready || this.applying > 0) {
            return;
        }
        List<KeySequence> bindings = new ArrayList<>(this.getBindings(mapping));
        List<KeySequence> replacement = nativeBindings(key, modifierMask);
        if (!bindings.isEmpty() && !replacement.contains(bindings.getFirst())) {
            bindings.removeFirst();
        }
        bindings.removeAll(replacement);
        bindings.addAll(0, replacement);
        this.setBindings(mapping, bindings);
    }

    private void mirror(KeyMapping mapping) {
        List<KeySequence> bindings = this.getBindings(mapping);
        InputConstants.Key primary = bindings.isEmpty() ? InputConstants.UNKNOWN : bindings.getFirst().last().key();
        if (!primary.equals(((KeyMappingAccessor) mapping).multikey$getKey()) || Platform.INSTANCE.nativeModifierMask(mapping) != 0) {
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
        List.copyOf(allMappings()).forEach(this::mirror);
        KeyMapping.resetMapping();
        this.fireChanged(null);
    }

    private static List<KeySequence> nativeBindings(KeyMapping mapping) {
        return nativeBindings(((KeyMappingAccessor) mapping).multikey$getKey(), Platform.INSTANCE.nativeModifierMask(mapping));
    }

    public static List<KeySequence> nativeBindings(InputConstants.Key key, int modifierMask) {
        return key.equals(InputConstants.UNKNOWN) ? List.of() : List.of(KeySequence.of(new KeyStroke(key, modifierMask)));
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
            LOG.error("Failed to load profile '{}'", name, e);
            return false;
        }
    }

    public String cycleProfile() {
        List<String> names = this.getProfiles();
        this.switchProfile(names.get((names.indexOf(this.profile.name()) + 1) % names.size()));
        return this.profile.name();
    }

    public void createProfile(String name, @Nullable String copyFrom) throws IOException {
        String unique = this.store.uniqueName(name);
        Profile created = copyFrom == null ? new Profile(unique) : this.profileNamed(copyFrom).copy(unique);
        this.store.save(created);
        this.activate(created);
    }

    public void renameProfile(String from, String to) throws IOException {
        Profile source = this.profileNamed(from);
        Profile renamed = this.store.rename(source, to);
        if (source == this.profile && renamed != source) {
            this.activate(renamed);
        }
    }

    public void deleteProfile(String name) throws IOException {
        this.store.delete(name);
        if (this.profile.name().equals(name)) {
            List<String> remaining = this.store.list();
            if (remaining.isEmpty()) {
                Profile fresh = new Profile(ProfileStore.DEFAULT_PROFILE);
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
        ProfileStore.save(this.profileNamed(name), target);
    }

    private Profile profileNamed(String name) throws IOException {
        return name.equals(this.profile.name()) ? this.profile : this.store.load(name);
    }

    private void activate(Profile next) {
        this.profile = next;
        this.settings.activeProfile = next.name();
        this.saveSettings();
        InputEngine.reset();
        this.invalidateAndApply();
    }

    private void persist(Profile profile) {
        try {
            this.store.save(profile);
        } catch (IOException e) {
            LOG.error("Failed to save profile '{}'", profile.name(), e);
        }
    }

    @Override
    public List<KeyStroke> getPendingChord() {
        return InputEngine.pendingChord();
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
                LOG.error("MultiKey trigger listener failed", e);
            }
        }
    }

    private void fireChanged(@Nullable KeyMapping mapping) {
        InputEngine.indexStale = true;
        for (ChangeListener listener : this.changeListeners) {
            try {
                listener.onBindingsChanged(mapping);
            } catch (RuntimeException e) {
                LOG.error("MultiKey change listener failed", e);
            }
        }
    }

    public static MutableComponent displayName(KeyMapping mapping) {
        List<KeySequence> bindings = get().getBindings(mapping);
        return bindings.isEmpty()
            ? InputConstants.UNKNOWN.getDisplayName().copy()
            : ComponentUtils.formatList(bindings, Component.literal(", "), sequence -> displayName(mapping, sequence));
    }

    public static MutableComponent displayName(KeyMapping mapping, KeySequence sequence) {
        return prefix(mapping).append(sequence.getDisplayName());
    }

    public static MutableComponent prefix(KeyMapping mapping) {
        KeyMapping modifier = debugModifier();
        return isDebugCombo(mapping) && !get().getBindings(modifier).isEmpty() ? primaryName(modifier).copy().append(" + ") : Component.empty();
    }

    public static Component primaryName(KeyMapping mapping) {
        List<KeySequence> bindings = get().getBindings(mapping);
        return bindings.isEmpty() ? InputConstants.UNKNOWN.getDisplayName() : bindings.getFirst().getDisplayName();
    }

    private static KeyMapping debugModifier() {
        return Minecraft.getInstance().options.keyDebugModifier;
    }

    private static boolean isDebugCombo(KeyMapping mapping) {
        return mapping.getCategory() == KeyMapping.Category.DEBUG && !mapping.getName().equals("key.debug.overlay") && mapping != debugModifier();
    }

    public static boolean isImpliedKey(KeyMapping mapping, InputConstants.Key key) {
        return isDebugCombo(mapping) && get().getBindings(debugModifier()).contains(KeySequence.of(new KeyStroke(key, 0)));
    }

    public static boolean collide(KeyMapping a, KeyMapping b) {
        return a != b && !a.getName().equals("key.debug.crash") && !b.getName().equals("key.debug.crash")
            && isDebugCombo(a) == isDebugCombo(b) && Platform.INSTANCE.contextsConflict(a, b)
            && get().getBindings(a).stream().anyMatch(sequence -> collide(b, sequence));
    }

    public static boolean collide(KeyMapping mapping, KeySequence sequence) {
        return get().getBindings(mapping).stream().anyMatch(other -> other.startsWith(sequence) || sequence.startsWith(other));
    }
}
