package org.wishy.browser;
public class ManagerTest {
    public static void main(String[] args) {
        for (int[] example : new int[][]{{600,30},{1200,60},{1800,90},{2400,120},{7200,120},{10800,120}}) {
            int duration = example[0], cutoff = duration-example[1];
            assert !Completion.reached(cutoff-1,duration);
            assert Completion.reached(cutoff,duration);
            assert Completion.reached(duration,duration);
        }
        Completion state = new Completion();
        assert state.accept("movie",7080,7200);
        assert !state.accept("movie",7079,7200);
        assert !state.accept("movie",7090,7200);
        assert state.accept("other",7079,7200);
        assert state.accept("movie",7000,7200);
        assert state.accept("movie",7080,7200);
        state.reset();
        assert state.accept("movie",7079,7200);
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
        assert m.currentId() == 7;
        m.select(9, () -> 99, removed::add);
        assert m.remove(9) == 99 && m.currentId() == 7;
        assert m.remove(7) == 77 && m.currentId() == -1;
        assert m.select(7, () -> 78, removed::add) == 78;
        assert m.currentId() == 7;
        assert ScrubClock.seconds(499)==0 && ScrubClock.seconds(500)==0;
        assert ScrubClock.seconds(2000)==7.5 && ScrubClock.seconds(4000)==47.5;
        assert ScrubClock.seconds(7000)==227.5 && ScrubClock.seconds(10000)==587.5;
        for(int ms=500;ms<12000;ms++) {
            double d=ScrubClock.seconds(ms+1)-ScrubClock.seconds(ms);
            int expected = ms < 2000 ? 5 : ms < 4000 ? 20 : ms < 7000 ? 60 : 120;
            assert ScrubClock.speed(ms)==expected;
            assert Math.abs(d - expected/1000.0)<1e-9;
        }
    }
}
