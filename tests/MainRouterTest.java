package studio.flow;

final class MainRouterTest {
    public static void main(String[] args) {
        for (String key : new String[]{"pl", "pickPl", "extPl", "dlTask"}) {
            MainRouter r = new MainRouter(key + ":nc:300");
            assert key.equals(r.key) && "nc:300".equals(r.argument) && r.index == 0;
            assert !r.keepInput;
            assert new MainRouter(key + ":19").index == 0;
        }
        for (String key : new String[]{"input","searchFilter","source","searchType","clear","forgetQueries"}) {
            assert new MainRouter(key).keepInput;
        }
        assert new MainRouter("together").kind == MainRouter.Kind.TOGETHER;
        assert new MainRouter("mode").kind == MainRouter.Kind.MODE;
        assert new MainRouter("reviewMix").kind == MainRouter.Kind.REVIEW_MIX;
        assert new MainRouter("cycleFolder:-1").index == -1;
        assert new MainRouter("like:23").index == 23;
        assert new MainRouter("tab:0").kind == MainRouter.Kind.LEGACY;
        assert new MainRouter("nextCard").kind != MainRouter.Kind.NEXT;
        System.out.println("PASS routing: opaque IDs, search input, typed transport and mix actions");
    }
}
