package com.firehome.manager;

public final class TabNavigationTest {
    public static void main(String[] args) {
        assert TabNavigation.next(0, 5, 1) == 1;
        assert TabNavigation.next(1, 5, -1) == 0;
        assert TabNavigation.next(0, 5, -1) == 0;
        assert TabNavigation.next(4, 5, 1) == 4;
        assert TabNavigation.next(-1, 5, 1) == -1;
        assert TabNavigation.next(0, 0, 1) == -1;
        assert TabNavigation.next(0, 5, 0) == -1;
        assert TabNavigation.returnToActive(true, true, false);
        assert !TabNavigation.returnToActive(true, true, true);
        assert !TabNavigation.returnToActive(true, false, false);
        assert !TabNavigation.returnToActive(false, true, false);
        long nearest = TabNavigation.horizontalScore(100,100,200,150,210,102,310,152,1);
        assert nearest < Long.MAX_VALUE;
        assert TabNavigation.horizontalScore(100,100,200,150,400,100,500,150,1) > nearest;
        assert TabNavigation.horizontalScore(100,100,200,150,210,0,310,50,1) == Long.MAX_VALUE;
        assert TabNavigation.horizontalScore(100,100,200,150,210,145,310,195,1) == Long.MAX_VALUE;
        assert TabNavigation.horizontalScore(100,100,200,150,0,100,90,150,1) == Long.MAX_VALUE;
        assert TabNavigation.horizontalScore(100,100,200,150,0,100,90,150,-1) < Long.MAX_VALUE;
        assert TabNavigation.horizontalScore(100,100,200,150,110,100,190,150,1) == Long.MAX_VALUE;
        System.out.println("TabNavigationTest: OK");
    }
}
