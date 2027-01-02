package studio.flow;

/** UI-thread primitives in logical dp. Hit boxes stay fixed during visual feedback. */
final class InteractionKit {
    private InteractionKit() {}
    static boolean ticks(String key) {
        switch(key) {
            case "toggleAutoSync": case "toggleHaptics": case "audioMotion":
            case "audioHeadroom": case "audioLevel": case "audioGap": case "audioFade":
            case "bookmark": case "toggleLyrics": case "selectMode": case "together":
            case "audioSkip": case "audioReset": case "searchFilter": case "foldGroups": case "audioVinyl": case "audioBypass": return true;
            default: return key.startsWith("section:") || key.startsWith("shelfView:")
                    || key.startsWith("accent:") || key.startsWith("filter:") || key.startsWith("searchType:") || key.startsWith("source:")
                    || key.startsWith("plFold:") || key.startsWith("plPlatform:") || key.startsWith("preset:");
        }
    }

    static boolean tickForTap(Studio u,String key){
        if(key.startsWith("tab:"))return !key.equals("tab:"+u.navSlot());
        if(key.startsWith("like:"))return true;
        switch(key){
            case "toggle": case "full": case "next": case "prev":
            case "nextCard": case "mode": return true;
        }
        if(!ticks(key))return false;
        return !key.equals("filter:"+u.filter) && !key.equals("plPlatform:"+u.playlistPlatform)
            && !key.equals("source:"+u.source) && !key.equals("searchType:"+u.searchPage.type)
            && !key.equals("preset:"+u.sound.preset) && !key.equals("section:"+u.shelf.category);
    }

    static boolean detent(String key,int before,int after){
        if(before==after)return false;
        if("crossfade".equals(key))return true;
        if("crossfeed".equals(key))return after==0||after==100;
        return (before<0 && after>=0)||(before>0 && after<=0);
    }

    // Only fill small controls without their own highlight. Never tint the whole sheet.
    static void fallback(Studio u){
        if(u.pressReleased||u.pressedKey.isEmpty()||u.pressPainted)return;
        for(int i=u.hits.size()-1;i>=0;i--){
            Studio.Hit hit=u.hits.get(i);
            if(!hit.key.equals(u.pressedKey)||!hit.has(u.pressX,u.pressY))continue;
            if(hit.h<=82 && hit.h>=20 && hit.w>=20){
                float r=Math.min(16,Math.min(hit.w,hit.h)*.45f);
                u.g.fill(hit.x+2,hit.y+2,hit.w-4,hit.h-4,r,0x19ffffff);
            }
            return;
        }
    }

    static void highlight(Studio u,String key,float x,float y,float w,float h) {
        if(!u.pressReleased && key.equals(u.pressedKey)){
            u.pressPainted=true;
            u.g.fill(x,y,w,h,Math.min(14,h/2),0x18ffffff);
        }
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
