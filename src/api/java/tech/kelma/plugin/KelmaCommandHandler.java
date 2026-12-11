package tech.kelma.plugin;

import java.util.Map;

/** Runs a command; the arguments and the result are JSON-compatible. */
@FunctionalInterface
public interface KelmaCommandHandler {
    Object invoke(Map<String, Object> arguments);
}
