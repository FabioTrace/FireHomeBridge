package com.firehome.manager;

public final class ReaderSessionTest {
    public static void main(String[] args) {
        ReaderSession reader = new ReaderSession();
        assert !reader.accepts(0L, 1L, 1L);
        long first = reader.start(42L);
        assert reader.accepts(first, 20L, 3020L);
        assert !reader.accepts(first, 20L, 3021L);
        assert !reader.accepts(first, 0L, 1L);
        assert !reader.accepts(first, 21L, 20L);
        reader.stop("stopped");
        reader.update(first, "late");
        assert !reader.running() && reader.status().equals("stopped");
        long second = reader.start(42L);
        assert second != first;
        assert !reader.accepts(first, 100L, 111L);
        reader.update(second, "OK");
        reader.update(first, "late");
        assert reader.status().equals("OK");
        assert reader.accepts(second, 100L, 111L);
        assert !ReaderSession.timely(100.011, 100100L, 100012L);
        assert ReaderSession.timely(100.012, 100100L, 100012L);
        assert ReaderSession.timely(100.111, 103111L, 0L);
        assert !ReaderSession.timely(100.111, 103112L, 0L);
        assert !ReaderSession.timely(100.111, 100110L, 0L);
        assert !ReaderSession.timely(Double.NaN, 100110L, 0L);
        System.out.println("ReaderSessionTest: OK");
    }
}
