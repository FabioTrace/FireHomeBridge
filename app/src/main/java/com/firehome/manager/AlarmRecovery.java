package com.firehome.manager;

import java.util.Objects;

/** One outstanding adjustment. All access is serialized by AlarmTuning in the app process. */
final class AlarmRecovery {
    static final class Entry {
        final String original; // null means absent. An empty string is a different value.
        final String modified;

        Entry(String original, String modified) {
            if (optimized(original) || !AlarmConfig.withZeroMinFuturity(original).equals(modified)) {
                throw new IllegalStateException("Invalid alarm recovery record");
            }
            this.original = original;
            this.modified = modified;
        }
    }

    interface Store {
        String read();
        boolean write(String value);
        Entry load();
        boolean save(Entry entry);
        boolean clear();
    }

    static boolean optimized(String value) {
        return "0".equals(AlarmConfig.minFuturity(value));
    }

    static boolean engage(Store store) {
        Entry pending = store.load();
        String current = store.read();
        if (pending != null) {
            if (pending.modified.equals(current)) return true;
            // An external change must never become the baseline for another adjustment.
            if (!Objects.equals(current, pending.original) || !store.clear()) return false;
        }
        if (optimized(current)) return true; // Already configured externally. No ownership.
        Entry entry = new Entry(current, AlarmConfig.withZeroMinFuturity(current));
        if (!store.save(entry)) return false;
        if (!Objects.equals(current, store.read())) return false;
        try {
            if (store.write(entry.modified) && entry.modified.equals(store.read())) return true;
        } catch (RuntimeException failure) {
            // The provider can fail after applying a change. Reconcile against the saved pair.
            restore(store);
            throw failure;
        }
        restore(store);
        return false;
    }

    static boolean restore(Store store) {
        Entry pending = store.load();
        if (pending == null) return true;
        String current = store.read();
        if (Objects.equals(current, pending.original)) return store.clear();
        if (!pending.modified.equals(current)) return false;
        if (!store.write(pending.original)) return false;
        return Objects.equals(store.read(), pending.original) && store.clear();
    }

    private AlarmRecovery() { }
}
