package tech.kelma.connect;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import tech.kelma.plugin.KelmaAccount;
import tech.kelma.plugin.KelmaAccounts;

/**
 * Anki-Connect's profiles, syncing and packages. Anki's profiles are Kelma's accounts on this device, named by the
 * name they sign in with (and their server, for one name on two servers). Each account has its own collection and
 * plugins, so switching stops KelmaConnect; it switches just after replying.
 */
final class AccountActions {
    /** How long switching waits, so the reply to {@code loadProfile} goes out first. */
    private static final long SWITCH_DELAY_MILLIS = 250;

    private final Lookups lookups;
    private final KelmaAccounts accounts;

    AccountActions(Lookups lookups, KelmaAccounts accounts) {
        this.lookups = lookups;
        this.accounts = accounts;
    }

    void registerInto(LegacyApi api) {
        api.register("getProfiles", (params, call) -> Lookups.kelma(() -> profiles().stream().map(Profile::name)
                .toList()));
        api.register("getActiveProfile", (params, call) -> Lookups.kelma(this::activeProfile));
        api.register("loadProfile", (params, call) -> Lookups.kelma(() -> load(params.text("name"))));
        api.register("sync", (params, call) -> Lookups.kelma(() -> {
            accounts.sync();
            return null;
        }));
        api.register("exportPackage", (params, call) -> Lookups.kelma(() -> exportPackage(params)));
        api.register("importPackage", (params, call) -> Lookups.kelma(() -> {
            Path path = path(params.text("path"));
            if (!Files.isRegularFile(path)) {
                throw new ActionError("file was not found: " + path);
            }
            lookups.collection.importFile(path.getFileName().toString(), read(path));
            return true;
        }));
    }

    private record Profile(String name, KelmaAccount account) {
    }

    /** The open account's profile name, or null when Kelma is used without an account. */
    String activeProfile() {
        KelmaAccount active = accounts.active();
        return profiles().stream().filter(profile -> profile.account.equals(active)).map(Profile::name)
                .findFirst().orElse(null);
    }

    /** The accounts by name; a name on more than one server gets its server too. */
    private List<Profile> profiles() {
        List<KelmaAccount> all = accounts.list();
        List<Profile> profiles = new ArrayList<>();
        for (KelmaAccount account : all) {
            long named = all.stream().filter(other -> other.getUsername().equals(account.getUsername())).count();
            boolean shared = named > 1;
            String name = shared ? account.getUsername() + " (" + account.getServer() + ")" : account.getUsername();
            profiles.add(new Profile(name, account));
        }
        return profiles;
    }

    private boolean load(String name) {
        Profile profile = profiles().stream().filter(it -> it.name.equals(name)).findFirst().orElse(null);
        if (profile == null) {
            return false;
        }
        if (!profile.account.equals(accounts.active())) {
            Thread switching = new Thread(() -> {
                try {
                    Thread.sleep(SWITCH_DELAY_MILLIS);
                    accounts.switchTo(profile.account);
                } catch (InterruptedException | RuntimeException ignored) {
                    // Kelma is closing, or the account went away meanwhile.
                }
            }, "KelmaConnect account switch");
            switching.setDaemon(true);
            switching.start();
        }
        return true;
    }

    /** False for a deck that doesn't exist, as Anki-Connect answers. */
    private boolean exportPackage(Params params) {
        String deck = params.text("deck");
        if (lookups.collection.decks().stream().noneMatch(it -> it.getName().equalsIgnoreCase(deck))) {
            return false;
        }
        byte[] apkg = lookups.collection.exportPackage(deck, params.bool("includeSched", false), true);
        try {
            Path path = path(params.text("path"));
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Files.write(path, apkg);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
        return true;
    }

    /** A path on this computer; a relative one is relative to the home folder. */
    private static Path path(String text) {
        Path path = Path.of(text);
        return path.isAbsolute() ? path : Path.of(System.getProperty("user.home")).resolve(path);
    }

    private static byte[] read(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }
}
