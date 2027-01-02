package studio.flow;

/** UI-thread primitives in logical dp. Hit boxes stay fixed during visual feedback. */
final class InteractionKit {
    private InteractionKit() {}
    static boolean ticks(String key) {
        switch(key) {
            case "toggleAutoSync": case "toggleHaptics": case "audioMotion":
            case "audioHeadroom": case "audioLevel": case "audioGap": case "audioFade":
            case "searchFilter": case "foldGroups": case "audioVinyl": case "audioBypass": return true;
            default: return key.startsWith("searchType:") || key.startsWith("source:")
                    || key.startsWith("plFold:") || key.startsWith("plPlatform:") || key.startsWith("preset:");
        }
    }

    static void highlight(Studio u,String key,float x,float y,float w,float h) {
        if(key.equals(u.pressedKey))
            u.g.fill(x,y,w,h,Math.min(14,h/2),0x18ffffff);
    }

    static float fraction(float value) {
        return Math.max(0,Math.min(1,value));
    }

    static void slider(Studio u,float left,float right,float y,float value,boolean enabled) {
        float length=(right-left)*fraction(value);
        u.g.fill(left,y-2,right-left,4,2,0x35ffffff);
        if(enabled && length>0) u.g.fill(left,y-2,length,4,2,u.accent());
        u.g.fill(left+length-7,y-7,14,14,7,Theme.TEXT_PRIMARY);
    }
}
