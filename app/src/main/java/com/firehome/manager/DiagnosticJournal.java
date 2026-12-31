package com.firehome.manager;

import java.util.ArrayDeque;

/** Bounded, process-local diagnostics. No disk writes or background polling. */
final class DiagnosticJournal {
    static final int CAPACITY = 384;
    static final int MAX_MESSAGE = 512;
    private static final ArrayDeque<String> entries = new ArrayDeque<>(CAPACITY);

    private DiagnosticJournal() { }

    static synchronized void record(long wall, long elapsed, String area, String message) {
        if (entries.size() >= CAPACITY) entries.removeFirst();
        String clean = message == null ? "" : message.replace('\r', ' ').replace('\n', ' ');
        if (clean.length() > MAX_MESSAGE) clean = clean.substring(0, MAX_MESSAGE) + "...";
        entries.addLast(wall + " | +" + elapsed + " ms | " + area + " | " + clean);
    }

    static synchronized String snapshot() {
        StringBuilder text = new StringBuilder();
        for (String entry : entries) text.append(entry).append('\n');
        return text.toString();
    }

    static synchronized void clear() { entries.clear(); }
}
