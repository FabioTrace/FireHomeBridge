package com.firehome.manager;

import java.util.Objects;

public final class AlarmRecoveryTest {
    static final class Fake implements AlarmRecovery.Store {
        AlarmRecovery.Entry pending;
        String current;
        boolean refuseSave, refuseWrite, refuseClear, dropWrite, failRead, failAfterWrite, changeOnSave;
        int writes;

        Fake(String current) { this.current = current; }

        public String read() {
            if (failRead) throw new SecurityException();
            return current;
        }

        public boolean write(String value) {
            writes++;
            if (refuseWrite) return false;
            if (!dropWrite) current = value;
            if (failAfterWrite) throw new SecurityException();
            return true;
        }

        public AlarmRecovery.Entry load() { return pending; }

        public boolean save(AlarmRecovery.Entry entry) {
            if (refuseSave) return false;
            pending = entry;
            if (changeOnSave) current = "another=1";
            return true;
        }

        public boolean clear() {
            if (refuseClear) return false;
            pending = null;
            return true;
        }
    }

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        for (String original : new String[] {null, "", "min_interval=8000, min_futurity=5000"}) {
            Fake f = new Fake(original);
            check(AlarmRecovery.engage(f), "engage");
            AlarmRecovery.Entry first = f.pending;
            check(AlarmRecovery.engage(f) && f.pending == first && f.writes == 1, "preserve baseline");
            f.refuseWrite = true;
            check(!AlarmRecovery.restore(f) && f.pending == first, "provider refused restore");
            f.refuseWrite = false;
            f.dropWrite = true;
            check(!AlarmRecovery.restore(f) && f.pending == first, "readback required");
            f.dropWrite = false;
            f.failRead = true;
            try {
                AlarmRecovery.restore(f);
                throw new AssertionError("read failure treated as absent");
            } catch (SecurityException expected) {
                check(f.pending == first, "retain on read failure");
            }
            f.failRead = false;
            f.refuseClear = true;
            check(!AlarmRecovery.restore(f) && f.pending == first, "failed clear");
            int before = f.writes;
            f.refuseClear = false;
            check(AlarmRecovery.restore(f) && f.writes == before, "idempotent recovery");
            check(f.pending == null && Objects.equals(f.current, original), "exact original");
        }

        Fake external = new Fake("min_futurity=0");
        check(AlarmRecovery.engage(external) && AlarmRecovery.restore(external)
                && external.writes == 0 && external.pending == null, "external zero");
        Fake changed = new Fake(null);
        AlarmRecovery.engage(changed);
        changed.current = "other=1";
        check(!AlarmRecovery.restore(changed) && !AlarmRecovery.engage(changed)
                && changed.pending != null && changed.writes == 1, "external change");
        Fake race = new Fake("min_interval=42");
        race.changeOnSave = true;
        check(!AlarmRecovery.engage(race) && race.writes == 0, "changed during save");
        Fake disk = new Fake(null);
        disk.refuseSave = true;
        check(!AlarmRecovery.engage(disk) && disk.writes == 0, "save before write");
        Fake denied = new Fake(null);
        denied.refuseWrite = true;
        check(!AlarmRecovery.engage(denied) && denied.pending == null, "unchanged after refusal");
        Fake failed = new Fake("x=7");
        failed.failAfterWrite = true;
        try {
            AlarmRecovery.engage(failed);
            throw new AssertionError("provider exception was suppressed");
        } catch (SecurityException expected) {
            check(failed.pending != null, "unverified rollback must preserve journal");
        }
        failed.failAfterWrite = false;
        check(AlarmRecovery.restore(failed) && "x=7".equals(failed.current), "recover later");
        try {
            new AlarmRecovery.Entry(null, "malformed");
            throw new AssertionError("invalid recovery record");
        } catch (IllegalStateException expected) { }
        System.out.println("AlarmRecoveryTest: OK");
    }
}
