package tech.kelma.plugin;

import java.util.Objects;

/**
 * An account: the name it signs in with, and its server.
 * A Kotlin data class in Kelma Review; this compile-only copy has its JVM shape.
 */
public final class KelmaAccount {
    private final String username;
    private final String server;

    public KelmaAccount(
            String username,
            String server) {
        this.username = username;
        this.server = server;
    }

    public String getUsername() {
        return username;
    }

    public String getServer() {
        return server;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KelmaAccount other
                && Objects.equals(username, other.username)
                && Objects.equals(server, other.server);
    }

    @Override
    public int hashCode() {
        return Objects.hash(username, server);
    }

    @Override
    public String toString() {
        return "KelmaAccount("
                + "username=" + username
                + ", server=" + server
                + ")";
    }
}
