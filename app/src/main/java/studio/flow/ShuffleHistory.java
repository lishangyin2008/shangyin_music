package studio.flow;

import java.util.*;

/** Main-thread shuffle history. Choosing a decoder is speculative until it starts. */
final class ShuffleHistory {
    static final int LIMIT = 512;
    private final ArrayList<String> path = new ArrayList<>();
    private int cursor = -1, pending = -1;

    void clear() {
        path.clear();
        cursor = pending = -1;
    }

    void cancelMove() { pending = -1; }

    void started(String uid) {
        if (pending >= 0 && path.get(pending).equals(uid)) cursor = pending;
        pending = -1;
        if (cursor >= 0 && path.get(cursor).equals(uid)) return; // seek, rebind, resume
        path.subList(cursor + 1, path.size()).clear();
        path.add(uid);
        if (path.size() > LIMIT) path.remove(0);
        cursor = path.size() - 1;
    }

    private Map<String,Integer> playable(Library lib) {
        Map<String,Integer> slots = new LinkedHashMap<>();
        for (int id : lib.queue) {
            if (id < 0 || id >= lib.songs.size()) continue;
            Library.Song song = lib.songs.get(id);
            if (song.playable()) slots.put(song.uid, id);
        }
        // Reorder/extension preserves the trail. Deleted entries must not reappear
        // when a later queue happens to contain the same song.
        for (int i = path.size() - 1; i >= 0; i--) {
            if (slots.containsKey(path.get(i))) continue;
            path.remove(i);
            if (cursor >= i) cursor--;
            if (pending == i) pending = -1;
            else if (pending > i) pending--;
        }
        return slots;
    }

    void queueChanged(Library lib) {
        if (!lib.queue.contains(lib.current)) clear();
        else playable(lib);
    }

    int choose(Library lib, int direction) {
        Map<String,Integer> slots = playable(lib);
        if (slots.isEmpty()) return lib.current;
        String current = lib.now().uid;
        int at = pending >= 0 ? pending : cursor;
        pending = -1;
        if (direction < 0) {
            // An unstarted manual/random request has no entry of its own.
            if (at >= 0 && path.get(at).equals(current) && at > 0) at--;
            if (at >= 0) return slots.get(path.get(pending = at));
            return slots.containsKey(current) ? lib.current : slots.values().iterator().next();
        }
        if (at + 1 < path.size()) return slots.get(path.get(pending = at + 1));
        if (slots.size() > 1) slots.remove(current);
        int pick = (int)(Math.random() * slots.size());
        for (int id : slots.values()) if (pick-- == 0) return id;
        return lib.current;
    }

    List<String> snapshot() { return new ArrayList<>(path); }
    int position() { return cursor; }

    void restore(Library lib, List<String> saved, int index) {
        clear();
        if (lib.mode != 2 || saved.size() > LIMIT || index < 0 || index >= saved.size()) return;
        path.addAll(saved);
        cursor = index;
        playable(lib);
    }
}
