package studio.flow;

import java.util.*;

/** One cyclic permutation per queue. Only a successful decoder start commits the cursor. */
final class ShuffleHistory {
    private final ArrayList<String> order = new ArrayList<>();
    private final Map<String,Integer> slots = new HashMap<>();
    private final Map<String,Integer> indices = new HashMap<>();
    private String current, pending;
    private long queueVersion = -1;
    long revision;

    void clear() {
        order.clear();
        slots.clear();
        indices.clear();
        current = pending = null;
        queueVersion = -1;
        revision++;
    }

    void cancelMove() { pending = null; }

    void started(Library lib) {
        sync(lib);
        String uid = lib.now().uid;
        if (slots.containsKey(uid)) current = uid;
        cancelMove();
    }

    void reshuffle(Library lib, boolean started) {
        clear();
        sync(lib);
        if (started) started(lib);
    }

    private void sync(Library lib) {
        if (queueVersion != lib.queueVersion) queueChanged(lib);
    }

    // Reordering or paging the source does not reroll surviving neighbours.
    void queueChanged(Library lib) {
        slots.clear();
        ArrayList<String> additions = new ArrayList<>();
        for (int id : lib.queue) {
            if (id < 0 || id >= lib.songs.size()) continue;
            Library.Song song = lib.songs.get(id);
            if (song.playable() && slots.putIfAbsent(song.uid, id) == null && !indices.containsKey(song.uid))
                additions.add(song.uid);
        }
        boolean changed = order.removeIf(uid -> !slots.containsKey(uid));
        if (!slots.containsKey(current)) current = null;
        if (!slots.containsKey(pending)) pending = null;
        boolean fresh = order.isEmpty();
        if (!additions.isEmpty()) {
            Collections.shuffle(additions);
            order.addAll(additions);
            if (fresh && !lib.songs.isEmpty()) {
                int anchor = order.indexOf(lib.now().uid);
                if (anchor > 0) Collections.swap(order, 0, anchor);
            }
            changed = true;
        }
        if (changed) {
            indices.clear();
            for (int i = 0; i < order.size(); i++) indices.put(order.get(i), i);
            revision++;
        }
        queueVersion = lib.queueVersion;
    }

    int choose(Library lib, int direction) {
        sync(lib);
        if (order.isEmpty()) return lib.current;
        // A burst can traverse several slots before the first decoder becomes ready.
        String anchor = pending != null && pending.equals(lib.now().uid) ? pending : current;
        Integer at = indices.get(anchor != null ? anchor : lib.now().uid);
        int next = at == null ? (direction < 0 ? order.size()-1 : 0)
                : Math.floorMod(at + direction, order.size());
        pending = order.get(next);
        return slots.get(pending);
    }

    // Retry in permutation order, without committing the failed request.
    int afterFailure(Library lib, java.util.function.Predicate<Library.Song> allowed) {
        sync(lib);
        Integer at = indices.get(lib.now().uid);
        if (at == null) return -1;
        for (int d = 1; d < order.size(); d++) {
            String uid = order.get((at+d) % order.size());
            if (uid.equals(current)) break;
            int id = slots.get(uid);
            if (allowed.test(lib.songs.get(id))) {
                pending = uid;
                return id;
            }
        }
        return -1;
    }

    List<String> snapshot() { return new ArrayList<>(order); }
    int position() { return current == null ? -1 : indices.get(current); }
    int committedSlot(int fallback) { return current == null ? fallback : slots.get(current); }

    void restore(Library lib, List<String> saved, int index) {
        clear();
        if (lib.mode != 2) return;
        // 0.14.6 stored a bounded trail with repeats. Keep each surviving UID once.
        for (String uid : saved) {
            if (uid != null && !uid.isEmpty() && indices.putIfAbsent(uid, order.size()) == null)
                order.add(uid);
        }
        if (index >= 0 && index < saved.size()) current = saved.get(index);
        queueChanged(lib);
    }
}
