package com.goodcontent.visibleforaging.compat.bees;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Bounded round-robin over live loaded-chunk collections, retaining cursors rather than snapshots. */
public final class FairColonyScan<K, T> {
    private final Map<K, Cursor<T>> cursors = new HashMap<>();
    private K nextKey;
    private static final class Cursor<T> {
        final Iterable<T> source;
        Iterator<T> iterator;
        Cursor(Iterable<T> source) { this.source = source; }
    }

    public void clear() { cursors.clear(); nextKey = null; }

    public List<T> scan(Map<K, ? extends Iterable<T>> loaded, int budget) {
        return scan(loaded, budget, value -> true, Integer.MAX_VALUE);
    }

    public List<T> scan(Map<K, ? extends Iterable<T>> loaded, int budget,
            java.util.function.Predicate<T> eligible, int resultLimit) {
        cursors.keySet().retainAll(loaded.keySet()); // never retain an unloaded chunk's iterator
        List<K> keys = new ArrayList<>(loaded.keySet());
        if (keys.isEmpty()) { nextKey = null; return List.of(); }
        int first = Math.max(0, keys.indexOf(nextKey));
        var pending = new ArrayDeque<K>(keys.size());
        for (int i = 0; i < keys.size(); i++) {
            K key = keys.get((first + i) % keys.size());
            Iterable<T> source = loaded.get(key);
            Cursor<T> cursor = cursors.get(key);
            if (cursor == null || cursor.source != source) cursors.put(key, new Cursor<>(source));
            pending.addLast(key);
        }
        List<T> values = new ArrayList<>();
        for (int probes = 0; probes < budget && !pending.isEmpty() && values.size() < resultLimit; probes++) {
            K key = pending.removeFirst();
            Cursor<T> cursor = cursors.get(key);
            try {
                if (cursor.iterator == null) cursor.iterator = cursor.source.iterator();
                if (cursor.iterator.hasNext()) {
                    T value = cursor.iterator.next();
                    // Retire a fully consumed collection even when this value filled resultLimit.
                    if (cursor.iterator.hasNext()) pending.addLast(key);
                    else cursor.iterator = null;
                    if (eligible.test(value)) values.add(value);
                } else cursor.iterator = null;
            } catch (ConcurrentModificationException changed) {
                // Native block-entity membership changed between scans; restart only this collection.
                cursor.iterator = null;
            }
        }
        nextKey = pending.isEmpty() ? keys.get((first + 1) % keys.size()) : pending.getFirst();
        return values;
    }
}
