package nl.orbinuity.glass.event;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import nl.orbinuity.glass.Glass;

public final class GlassEvent<E> {
    private static final Set<GlassEvent<?>> ALL_EVENTS =
            Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private final List<ListenerEntry<E>> listeners = new CopyOnWriteArrayList<>();

    private record ListenerEntry<E>(EventPriority priority, boolean receiveCancelled, Consumer<E> listener) {}

    private GlassEvent() {
        ALL_EVENTS.add(this);
    }

    public static <E> GlassEvent<E> create() {
        return new GlassEvent<>();
    }

    public Runnable register(Consumer<E> listener) {
        return this.register(EventPriority.NORMAL, false, listener);
    }

    public Runnable register(EventPriority priority, Consumer<E> listener) {
        return this.register(priority, false, listener);
    }

    public synchronized Runnable register(EventPriority priority, boolean receiveCancelled, Consumer<E> listener) {
        ListenerEntry<E> entry = new ListenerEntry<>(priority, receiveCancelled, listener);
        this.listeners.add(entry);
        this.listeners.sort(Comparator.comparingInt(e -> e.priority().ordinal()));
        return () -> this.listeners.remove(entry);
    }

    public boolean unregister(Consumer<E> listener) {
        return this.listeners.removeIf(e -> e.listener().equals(listener));
    }

    public boolean hasListeners() {
        return !this.listeners.isEmpty();
    }

    public E post(E event) {
        for (ListenerEntry<E> entry : this.listeners) {
            if (event instanceof CancellableEvent cancellable && cancellable.isCancelled() && !entry.receiveCancelled()) {
                continue;
            }
            try {
                entry.listener().accept(event);
            } catch (Throwable t) {
                Glass.LOGGER.error("Unhandled exception in GlassEvent listener for {}", event.getClass().getName(), t);
            }
        }
        return event;
    }

    public void post(Supplier<E> factory) {
        if (!this.listeners.isEmpty()) {
            this.post(factory.get());
        }
    }

    public boolean postCancelled(Supplier<E> factory) {
        if (this.listeners.isEmpty()) {
            return false;
        }
        E event = this.post(factory.get());
        return event instanceof CancellableEvent cancellable && cancellable.isCancelled();
    }

    public void clear() {
        this.listeners.clear();
    }

    public static void clearAll() {
        synchronized (ALL_EVENTS) {
            for (GlassEvent<?> event : ALL_EVENTS) {
                event.clear();
            }
        }
    }
}