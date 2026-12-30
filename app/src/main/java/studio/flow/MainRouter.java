package studio.flow;

/** Decode the Canvas action once. Opaque playlist/task IDs can contain colons. */
final class MainRouter {
    enum Kind {
        MODE, PREVIOUS, TOGGLE, NEXT, TOGETHER, SYNC_LOCAL, REVIEW_MIX, CLEAR_MIX, SAVE_REMOTE,
        LEGACY
    }

    final Kind kind;
    final String key;
    final String argument;
    final int index;
    final boolean keepInput;

    MainRouter(String code) {
        int split = code.indexOf(':');
        key = split < 0 ? code : code.substring(0, split);
        argument = split < 0 ? "" : code.substring(split + 1);
        switch (key) {
            case "mode": kind = Kind.MODE; break;
            case "prev": kind = Kind.PREVIOUS; break;
            case "next": kind = Kind.NEXT; break;
            case "together": kind = Kind.TOGETHER; break;
            case "toggle": kind = Kind.TOGGLE; break;
            case "syncLocal": kind = Kind.SYNC_LOCAL; break;
            case "reviewMix": kind = Kind.REVIEW_MIX; break;
            case "clearMix": kind = Kind.CLEAR_MIX; break;
            case "saveRemote": kind = Kind.SAVE_REMOTE; break;
            default: kind = Kind.LEGACY;
        }
        switch (key) {
            case "pl": case "pickPl": case "extPl": case "dlTask":
                index = 0;
                break;
            default:
                index = number(argument);
        }
        switch (key) {
            case "input": case "searchFilter": case "source":
            case "searchType": case "clear": case "forgetQueries":
                keepInput = true;
                break;
            default: keepInput = false;
        }
    }

    private static int number(String text) {
        if (text.isEmpty()) return 0;
        try { return Integer.parseInt(text); }
        catch (NumberFormatException invalid) { return 0; }
    }
}
