package tech.kelma.connect;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Pages of a search, as API v1 gives them: the first page snapshots the matching ids in order, and its cursor reads
 * the next page of that snapshot (each cursor once). Snapshots last ten minutes; at most 100 are kept.
 */
final class Cursors {
    private static final long LIFETIME_MILLIS = 10 * 60 * 1000L;
    private static final int MAX_SNAPSHOTS = 100;

    private record Snapshot(String key, List<Long> ids, int offset, long createdAt) {
    }

    /** One page of ids, and the cursor for the next (null on the last page). */
    record Page(List<Long> ids, String nextCursor, boolean continued) {
    }

    private final Map<String, Snapshot> snapshots = new LinkedHashMap<>();

    /**
     * A page: from [cursor]'s snapshot when given (it must belong to the same [key]: the search, its options and
     * the session), else the first page of [search].
     */
    synchronized Page page(String key, String cursor, int limit, Supplier<List<Long>> search) {
        long now = System.currentTimeMillis();
        snapshots.values().removeIf(snapshot -> now - snapshot.createdAt > LIFETIME_MILLIS);
        List<Long> ids;
        int offset;
        if (cursor != null) {
            Snapshot snapshot = snapshots.remove(cursor);
            if (snapshot == null || !snapshot.key.equals(key)) {
                throw V1Error.staleCursor();
            }
            ids = snapshot.ids;
            offset = snapshot.offset;
        } else {
            ids = search.get();
            offset = 0;
        }
        int from = Math.min(offset, ids.size());
        List<Long> page = new ArrayList<>(ids.subList(from, Math.min(ids.size(), offset + limit)));
        String next = null;
        if (offset + limit < ids.size()) {
            while (snapshots.size() >= MAX_SNAPSHOTS) {
                snapshots.remove(snapshots.keySet().iterator().next());
            }
            next = UUID.randomUUID().toString();
            snapshots.put(next, new Snapshot(key, ids, offset + limit, now));
        }
        return new Page(page, next, cursor != null);
    }

    /** An {@code IdPage}. */
    static Map<String, Object> idPage(List<Long> ids, String nextCursor) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ids", V1Context.idStrings(ids));
        result.put("nextCursor", nextCursor);
        return result;
    }
}
