package dev.osmii.multikey.gui;

import dev.osmii.multikey.MultiKey;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * Native open/save dialogs through LWJGL's tinyfd (shipped with Minecraft). Dialogs run on a background thread so the
 * game keeps rendering; results are delivered on the client thread. {@code null} means cancelled or unavailable.
 */
final class FileDialogs {
    private static final AtomicBoolean OPEN = new AtomicBoolean();

    private FileDialogs() {
    }

    static void open(String title, Path directory, Consumer<@Nullable Path> callback) {
        run(callback, () -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(2);
                filters.put(stack.UTF8("*.json"));
                filters.put(stack.UTF8("*.txt"));
                filters.flip();
                return TinyFileDialogs.tinyfd_openFileDialog(title, directory.toAbsolutePath() + java.io.File.separator, filters,
                    "MultiKey profile or options.txt", false);
            }
        });
    }

    static void save(String title, Path suggested, Consumer<@Nullable Path> callback) {
        run(callback, () -> {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer filters = stack.mallocPointer(1);
                filters.put(stack.UTF8("*.json"));
                filters.flip();
                return TinyFileDialogs.tinyfd_saveFileDialog(title, suggested.toAbsolutePath().toString(), filters, "MultiKey profile");
            }
        });
    }

    private static void run(Consumer<@Nullable Path> callback, java.util.function.Supplier<@Nullable String> dialog) {
        if (!OPEN.compareAndSet(false, true)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Thread thread = new Thread(() -> {
            Path result = null;
            try {
                String path = dialog.get();
                if (path != null && !path.isBlank()) {
                    result = Path.of(path);
                }
            } catch (Throwable t) {
                MultiKey.LOG.warn("Native file dialog failed", t);
            } finally {
                OPEN.set(false);
            }
            Path finalResult = result;
            minecraft.execute(() -> callback.accept(finalResult));
        }, "MultiKey file dialog");
        thread.setDaemon(true);
        thread.start();
    }
}
