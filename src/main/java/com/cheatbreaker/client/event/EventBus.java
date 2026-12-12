package com.cheatbreaker.client.event;

import com.cheatbreaker.client.event.Event;
import com.cheatbreaker.client.util.Logging;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class EventBus {
    public ConcurrentHashMap<Class<? extends Event>, CopyOnWriteArrayList<Consumer>> classValueToCopyOnWriteArrayListMap = new ConcurrentHashMap();
    private final ConcurrentHashMap<Class<?>, CopyOnWriteArrayList<Consumer>> handlerCache = new ConcurrentHashMap();

    /** Pre-combine handlers for all superclasses once per event type. */
    private CopyOnWriteArrayList<Consumer> collectHandlers(Class<?> eventClass) {
        CopyOnWriteArrayList<Consumer> all = new CopyOnWriteArrayList<>();
        for (Class<?> clazz = eventClass; clazz != null && clazz != Event.class; clazz = clazz.getSuperclass()) {
            CopyOnWriteArrayList<Consumer> list = this.classValueToCopyOnWriteArrayListMap.get(clazz);
            if (list != null) {
                all.addAll(list);
            }
        }
        return all;
    }

    public void handleEvent(Event event) {
        try {
            CopyOnWriteArrayList<Consumer> handlers = this.handlerCache.get(event.getClass());
            if (handlers == null) {
                handlers = this.handlerCache.computeIfAbsent(event.getClass(), this::collectHandlers);
            }

            // Indexed loop: same snapshot semantics as forEach (a handler may
            // unregister during dispatch) without allocating an iterator or a
            // capturing lambda on every dispatch, and this runs dozens of times
            // per frame. Most event types have no subscribers; skip entirely.
            if (!handlers.isEmpty()) {
                for (int i = 0; i < handlers.size(); i++) {
                    handlers.get(i).accept(event);
                }
            }
        }
        catch (Exception exception) {
            Logging.error("EventBus [" + event.getClass() + "]", new Object[0]);
            exception.printStackTrace();
        }
    }

    public <T extends Event> boolean checkClass(Class<T> clazz, Consumer<T> consumer) {
        CopyOnWriteArrayList<Consumer> copyOnWriteArrayList = this.classValueToCopyOnWriteArrayListMap.get(clazz);
        boolean removed = copyOnWriteArrayList != null && copyOnWriteArrayList.remove(consumer);
        if (removed) {
            this.handlerCache.clear();
        }
        return removed;
    }

    public <T extends Event> boolean checkClass2(Class<T> clazz2, Consumer<T> consumer) {
        boolean added = this.classValueToCopyOnWriteArrayListMap.computeIfAbsent(clazz2, clazz -> new CopyOnWriteArrayList()).add(consumer);
        if (added) {
            this.handlerCache.clear();
        }
        return added;
    }

    /**
     * Registers a whole handler map with a single cache invalidation. Mods
     * register ~10 handlers when enabled; doing that one by one cleared the
     * global dispatch cache once per handler.
     */
    public void checkClassAll(java.util.Map<Class<? extends Event>, Consumer> handlers) {
        if (handlers == null || handlers.isEmpty()) {
            return;
        }

        for (java.util.Map.Entry<Class<? extends Event>, Consumer> entry : handlers.entrySet()) {
            this.classValueToCopyOnWriteArrayListMap
                .computeIfAbsent(entry.getKey(), clazz -> new CopyOnWriteArrayList())
                .add(entry.getValue());
        }

        this.handlerCache.clear();
    }

    /** Removes a whole handler map with a single cache invalidation. */
    public void removeClassAll(java.util.Map<Class<? extends Event>, Consumer> handlers) {
        if (handlers == null || handlers.isEmpty()) {
            return;
        }

        boolean removed = false;
        for (java.util.Map.Entry<Class<? extends Event>, Consumer> entry : handlers.entrySet()) {
            CopyOnWriteArrayList<Consumer> list = this.classValueToCopyOnWriteArrayListMap.get(entry.getKey());
            if (list != null && list.remove(entry.getValue())) {
                removed = true;
            }
        }

        if (removed) {
            this.handlerCache.clear();
        }
    }
}
