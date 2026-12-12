package tech.kelma.plugin;

import java.util.List;

/** The Kelma accounts on this device (capability {@code Accounts}). */
public interface KelmaAccounts {
    List<KelmaAccount> list();

    KelmaAccount active();

    boolean switchTo(KelmaAccount account);

    void sync();
}
