package com.firehome.manager;

public final class DiagnosticJournalTest {
    public static void main(String[] args) {
        DiagnosticJournal.clear();
        assert DiagnosticJournal.snapshot().isEmpty();
        for (int i = 0; i < DiagnosticJournal.CAPACITY + 5; i++)
            DiagnosticJournal.record(i, i * 2L, "HOME", "event " + i);
        String[] lines = DiagnosticJournal.snapshot().split("\\n");
        assert lines.length == DiagnosticJournal.CAPACITY;
        assert lines[0].endsWith("event 5");
        assert lines[lines.length-1].endsWith("event " + (DiagnosticJournal.CAPACITY + 4));
        DiagnosticJournal.clear();
        StringBuilder longMessage = new StringBuilder("a\nb\rc");
        for (int i = 0; i < 1000; i++) longMessage.append('x');
        DiagnosticJournal.record(1, 2, "RAM", longMessage.toString());
        String snapshot = DiagnosticJournal.snapshot();
        assert snapshot.contains("a b c");
        assert snapshot.length() < DiagnosticJournal.MAX_MESSAGE + 80;
        assert snapshot.split("\\n").length == 1;
        System.out.println("DiagnosticJournalTest: OK");
    }
}
