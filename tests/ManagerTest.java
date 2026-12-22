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
        assert WebsiteManager.jump(1199)==10 && WebsiteManager.jump(1200)==30 && WebsiteManager.jump(3000)==60;
    }
}
