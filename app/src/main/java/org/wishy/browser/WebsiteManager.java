package org.wishy.browser;

import java.util.LinkedHashMap;
import java.util.function.Supplier;
import java.util.function.Consumer;

/** Logical site IDs are independent of the two-entry live WebView cache. */
final class WebsiteManager<T> {
    private final LinkedHashMap<Integer,T> live = new LinkedHashMap<>();
    private int current = -1, previous = -1;

    int currentId() { return current; }
    int alternate() { return previous >= 0 ? previous : (current == 0 ? 1 : 0); }
    T remove(int id) {
        if (id == previous) previous = -1;
        if (id == current) { current = previous; previous = -1; }
        return live.remove(id);
    }
    T get(int id) { return live.get(id); }
    void each(Consumer<T> action) { live.values().forEach(action); }

    T select(int id, Supplier<T> factory, Consumer<T> dispose) {
        T value = live.remove(id);
        if (id != current) {
            previous = current;
            current = id;
        }
        if (value == null) {
            if (live.size() >= 2) {
                Integer oldest = live.keySet().iterator().next();
                dispose.accept(live.remove(oldest));
            }
            value = factory.get();
        }
        live.put(id, value);
        return value;
    }

}
