package tech.kelma.plugin;

import java.util.Set;

/** The plugin's own small store of JSON-compatible values. */
public interface KelmaSettings {
    Object get(String key);

    void put(String key, Object value);

    void remove(String key);

    Set<String> keys();
}
