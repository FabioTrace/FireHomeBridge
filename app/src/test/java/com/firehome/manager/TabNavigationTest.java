package com.firehome.manager;

public final class TabNavigationTest {
    public static void main(String[] args) {
        assert TabNavigation.next(0, 5, 1) == 1;
        assert TabNavigation.next(1, 5, -1) == 0;
        assert TabNavigation.next(0, 5, -1) == 4;
        assert TabNavigation.next(4, 5, 1) == 0;
        assert TabNavigation.next(-1, 5, 1) == -1;
        assert TabNavigation.next(0, 0, 1) == -1;
        assert TabNavigation.next(0, 5, 0) == -1;
        assert TabNavigation.returnToActive(true, true, false);
        assert !TabNavigation.returnToActive(true, true, true);
        assert !TabNavigation.returnToActive(true, false, false);
        assert !TabNavigation.returnToActive(false, true, false);
        System.out.println("TabNavigationTest: OK");
    }
}
