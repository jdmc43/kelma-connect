package tech.kelma.connect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import tech.kelma.plugin.KelmaAccount;
import tech.kelma.plugin.KelmaAccounts;
import tech.kelma.plugin.KelmaPluginException;

/** The accounts on a device, for tests: which is open, and the switches and syncs asked for. */
final class FakeAccounts implements KelmaAccounts {
    final List<KelmaAccount> accounts = new ArrayList<>();
    final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    KelmaAccount active;
    String syncFailure;

    @Override
    public List<KelmaAccount> list() {
        return accounts;
    }

    @Override
    public KelmaAccount active() {
        return active;
    }

    @Override
    public boolean switchTo(KelmaAccount account) {
        asked.add("switch " + account.getUsername());
        return accounts.contains(account);
    }

    @Override
    public void sync() {
        asked.add("sync");
        if (syncFailure != null) {
            throw new KelmaPluginException(KelmaPluginException.Kind.Unavailable, syncFailure);
        }
    }
}
