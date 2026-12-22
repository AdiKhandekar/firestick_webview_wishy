package org.wishy.browser;
public class ManagerTest {
    public static void main(String[] args) {
        WebsiteManager<Integer> m = new WebsiteManager<>();
        java.util.List<Integer> removed = new java.util.ArrayList<>();
        m.select(0, () -> 40, removed::add);
        assert m.alternate() == 1;
        m.select(1, () -> 50, removed::add);
        m.select(2, () -> 60, removed::add);
        assert removed.size() == 1 && removed.get(0) == 40;
        assert m.get(0) == null && m.alternate() == 1;
        assert m.select(m.alternate(), () -> -1, removed::add) == 50;
        assert m.alternate() == 2;
        assert m.select(m.alternate(), () -> -1, removed::add) == 60;
        assert m.remove(2) == 60 && m.get(2) == null;
        assert m.select(7, () -> 77, removed::add) == 77;
        assert m.alternate() == 1 && m.get(1) == 50;
        assert m.remove(1) == 50 && m.get(1) == null;
        assert ScrubClock.seconds(500)==0 && ScrubClock.seconds(1000)==1;
        assert ScrubClock.seconds(2000)==3 && ScrubClock.seconds(4000)==13;
        assert ScrubClock.seconds(5000)==18 && ScrubClock.seconds(10000)==68;
        assert ScrubClock.seconds(11000)==88;
        for(int ms=500;ms<12000;ms++) {
            double d=ScrubClock.seconds(ms+1)-ScrubClock.seconds(ms);
            assert d>0 && d<=0.02001;
        }
    }
}
