package tech.kelma.plugin;

import java.util.Map;

/** Notices one of Kelma's events. */
@FunctionalInterface
public interface KelmaEventHandler {
    void onEvent(String name, Map<String, Object> attributes);
}
