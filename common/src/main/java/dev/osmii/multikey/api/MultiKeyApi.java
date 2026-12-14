package dev.osmii.multikey.api;

import dev.osmii.multikey.core.BindingManager;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public interface MultiKeyApi {
    int API_VERSION = 1;

    static MultiKeyApi get() {
        return BindingManager.get();
    }

    List<KeySequence> getBindings(KeyMapping mapping);

    void setBindings(KeyMapping mapping, List<KeySequence> bindings);

    void resetBindings(KeyMapping mapping);

    List<KeySequence> getDefaultBindings(KeyMapping mapping);

    void registerDefaultBindings(String mappingName, List<KeySequence> defaults);

    default void registerDefaultBindings(KeyMapping mapping, KeySequence... defaults) {
        this.registerDefaultBindings(mapping.getName(), List.of(defaults));
    }

    Component getBindingsDisplayName(KeyMapping mapping);

    List<KeyStroke> getPendingChord();

    void addTriggerListener(TriggerListener listener);

    void removeTriggerListener(TriggerListener listener);

    String getActiveProfile();

    List<String> getProfiles();

    boolean switchProfile(String name);

    void addChangeListener(ChangeListener listener);

    void removeChangeListener(ChangeListener listener);

    @FunctionalInterface
    interface TriggerListener {
        void onTriggered(KeyMapping mapping, KeySequence binding);
    }

    @FunctionalInterface
    interface ChangeListener {
        void onBindingsChanged(@Nullable KeyMapping mapping);
    }
}
