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

            // Enhanced for: same snapshot semantics as forEach (a handler may
            // unregister during dispatch) without allocating a capturing lambda on
            // every dispatch, and this runs dozens of times per frame.
            // Most event types have no subscribers; skip the iterator allocation.
            if (!handlers.isEmpty()) {
                for (Consumer consumer : handlers) {
                    consumer.accept(event);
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
}
