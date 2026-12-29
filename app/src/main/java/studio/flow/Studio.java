package studio.flow;

import static studio.flow.Icons.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.Playlist;
import studio.flow.provider.ArtistInfo;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/**
 * ShangyinMusic 0.5 统一场景图（Android Canvas + 桌面预览共用）。
 * 克制烟熏液态玻璃 + 封面自适应强调色 + Bento 网格操作面板 + Apple Inset Grouped 设置中心 + 同步歌词视图。
 */
final class Studio {
    final Library lib;
    final MotionStyle homeFx=new MotionStyle(),playerFx=new MotionStyle(),sheetFx=new MotionStyle();
    final MotionStyle[] motionStyles={homeFx,playerFx,sheetFx};
    private MotionStyle surface=homeFx;
    String motionLabel(){
        String name=homeFx.name();
        return name.equals(playerFx.name())&&name.equals(sheetFx.name())?name:"分模块";
    }
    static final int WHITE = Theme.TEXT_PRIMARY, SECOND = Theme.TEXT_SECONDARY,
        BLUE = 0xffe4e9f2, ROSE = Theme.DANGER, GREEN = Theme.SUCCESS;
    static final String BRAND = "ShangyinMusic";
    static final String[] TABS = {"首页", "唱片架", "我的"};
    static final int[] SKY = Theme.AMBIENT;
    static final int[] GLOW = Theme.COVER_GLOW;
    static int artIndex(Song s) { return s.art < 0 ? Math.abs(s.name.hashCode() % 4) : s.art; }

    static class Hit {
        final float x, y, w, h;
        final String key, label;
        Hit(float X, float Y, float W, float H, String k, String l) {
            x = X; y = Y; w = W; h = H; key = k; label = l;
        }
        boolean has(float a, float b) { return a >= x && a < x + w && b >= y && b < y + h; }
    }

    final ArrayList<Hit> hits = new ArrayList<>();
    final Navigation navigation=new Navigation();
    final ArrayList<String> recentQueries=new ArrayList<>();
    final ShelfPage shelf=new ShelfPage();
    int navSlot(){return navigation.slot(tab);}
    int tab, index, filter, position, length, source;
    boolean playing, player, editing, accountActive;
    boolean neteaseBound, qqBound, extLoading, extTracksLoading, extRetry;
    boolean lyricsOpen, hapticsEnabled = true, autoSyncPlaylists = true;
    boolean downloadRunning, downloadPaused;
    int accentMode = Theme.ACCENT_COVER;
    int globalSourceOrder;
    int artistBioPriority; // 0=网易云优先, 1=QQ 音乐优先
    boolean artistLoading, artistBioExpanded;
    ArtistInfo activeArtist;
    final ArrayList<ArtistInfo> artistResults = new ArrayList<>();
    String versionLabel="0.13.1";
    String query = "", sheet = "", status = "", onlineStatus = "", sourceLabel = "", activePlaylistId = "", extPlaylistStatus = "";
    String defaultQualityLabel = "极高 320k", defaultFormatLabel = "原始格式", cacheSizeText = "0.0 MB";
    String neteaseBadge = "未绑定", qqBadge = "未绑定", backupStatusText = "资料库保存在本机";
    final Set<Integer> selected = new LinkedHashSet<>();
    final ArrayList<OnlineTrack> onlineResults = new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseCreated = new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseSubscribed = new ArrayList<>();
    final ArrayList<RemotePlaylist> qqPlaylists = new ArrayList<>();
    final LyricStage stage=new LyricStage();
    final SoundPanel audio=new SoundPanel();
    SoundProfile sound=new SoundProfile();
    boolean scrubbing,guide,switching;
    int actualTier;
    String details="",output="等待音频输出",effects="原声直通";
    float seekStart=30,seekEnd;
    float lyricMix=-1,lyricFocus=0,spin=0,seekMix=0;
    float lyricAmount(){return lyricMix<0?(lyricsOpen?1:0):Spring.clamp(lyricMix,0,1);}
    float lyricFocusAmount(){return Spring.clamp(lyricFocus,0,1);}
    boolean currentCached,currentLocal,currentCaching;
    Listening listening=new Listening();
    final ArrayList<RemotePlaylist> feed=new ArrayList<>();
    final ArrayList<Integer> offlineIds=new ArrayList<>(),sleeves=new ArrayList<>();
    final HashMap<Integer,String> sizes=new HashMap<>();
    final Set<String> albums=new HashSet<>();
    final CollectionView collection=new CollectionView();
    int lyricDelay=2200,fontStep=1,lyricOffset,queueRow;
    long limit;
    boolean directPlay=true,translation=true,lyricsLoading;
    String usb="已关闭";
    String offlineCacheText="0.0 MB";
    interface CoverHook { void needSong(int index); }
    CoverHook coverHook;
    Lyrics.Sheet lyricsSheet = Lyrics.EMPTY;
    DownloadQueue downloadQueue = new DownloadQueue();
    RemotePlaylist activeExtPlaylist;
    OnlineTrack pendingOnlineTrack;
    int pendingPickSongIdx = -1;
    float w, h, scroll, maxScroll, top, nav, mini, coverH, coverW, deckY, drag, seekY, sheetY, sheetScroll, sheetMax, lower, upper;

    // 物理动画状态（默认静止终态）
    float deckPos = Float.NaN;
    float cardScale = 1f, cardTilt = 0f, shimmerX = 0.35f;
    float tabPill = -1f, tabStretch = 0f;
    float filterPill = -1f;
    float playerOpen = -1f;
    float sheetOpen = -1f;
    String renderSheet = "";
    float coverBreath = -1f;
    float trackSlide = 0f;
    int bgFrom = SKY[0], bgTo = SKY[0], glowFrom = GLOW[0], glowTo = GLOW[0];
    boolean frosted,adaptiveTone;
    private boolean lens;
    float tabLift,playAmount=-1;
    void transport(float x,float y,float size){
        float t=playAmount<0||sound.reduceMotion?(playing?1:0):Spring.clamp(playAmount,0,1);
        float turn=(float)Math.sin(t*Math.PI);
        if(turn>.01f){
            g.save();
            g.rotate(turn*12,x,y);
            g.scale(1-.19f*turn,1+.07f*turn,x,y);
        }
        if(t<1)icon(PLAY,x+size*.04f,y,size,0,Spring.withAlpha(Theme.TEXT_PRIMARY,1-t));
        if(t>0)icon(PAUSE,x,y,size,0,Spring.withAlpha(Theme.TEXT_PRIMARY,t));
        if(turn>.01f)g.restore();
    }
    private static final String[] NAV_ICONS={HOME,LIB,USER};
    private static final String[] NAV_KEYS={"tab:0","tab:1","tab:2"};
    private static final String[] MINI_LABELS={"喜欢","播放或暂停","下一首"};
    static float tabAt(float x,float width){return Navigation.tabAt(x,width);}
    static boolean expand(float progress,float dy,float vy){
        if(Math.abs(vy)>480)return vy<0;
        if(Math.abs(dy)>78)return dy<0;
        return progress>=.5f;
    }
    float keyboardHeight;
    float contentBottom(){return Navigation.listEnd(mini,h,tab==Navigation.SEARCH?keyboardHeight:0);}
    float bgMix = 1f, ambientPhase = 0f;
    float toastAlpha = -1f;
    String pressedKey = "";
    float pressScale = 1f;
    float overscrollY = 0f;

    Brush g;
    Studio(Library l) { lib = l; }

    int accent() {
        int tone = (lib.deck.isEmpty() ? 0 : artIndex(lib.songs.get(lib.deck.get(wrapIndex(Math.round(resolvedDeckPos(lib.deck.size())), lib.deck.size())))));
        return Spring.lerpColor(Theme.accentFor(accentMode,tone),Theme.accentFor(accentMode,artIndex(lib.now())),resolvedPlayer());
    }

    /** playerOpen == -1f 为静止哨兵；关闭时的微幅负值用于驱动底栏回弹缓冲。 */
    float rawPlayer() { return playerOpen <= -0.5f ? (player ? 1f : 0f) : Spring.clamp(playerOpen, -0.10f, 1.06f); }
    float resolvedPlayer() { return Spring.clamp(rawPlayer(), 0f, 1.06f); }
    float resolvedSheet() { return sheetOpen < 0f ? (sheet.isEmpty() ? 0f : 1f) : Spring.clamp(sheetOpen, 0f, 1.06f); }
    String activeSheet() { return !sheet.isEmpty() ? sheet : renderSheet; }
    float resolvedTabPill() { return tabPill <= -.5f ? navSlot() : Spring.clamp(tabPill, -0.2f, 2.2f); }
    float resolvedFilterPill() { return filterPill < 0f ? filter : Spring.clamp(filterPill, -0.2f, 4.2f); }
    float resolvedCoverBreath() { return coverBreath < 0f ? (playing ? 1f : 0.94f) : Spring.clamp(coverBreath, 0.84f, 1.06f); }
    float resolvedToastAlpha() { return toastAlpha < 0f ? (status.isEmpty() ? 0f : 1f) : Spring.clamp(toastAlpha, 0f, 1f); }
    float pressFactor(String key) { return !pressedKey.isEmpty() && pressedKey.equals(key) ? pressScale : 1f; }

    private int wrapIndex(int i, int n) { return n <= 0 ? 0 : ((i % n) + n) % n; }
    float resolvedDeckPos(int n) {
        if (n <= 0) return 0f;
        if (!Float.isNaN(deckPos)) return deckPos;
        return index + Math.max(-1.05f, Math.min(1.05f, drag));
    }

    void hit(float x, float y, float width, float height, String key, String label) {
        float yy = Math.max(y, upper), hh = Math.min(y + height, lower) - yy;
        if (hh > 0 && width > 0) hits.add(new Hit(x, yy, width, hh, key, label));
    }
    String at(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).has(x, y)) return hits.get(i).key;
        return "";
    }
    void left(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 0, width); }
    void center(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 1, width); }
    void right(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 2, width); }
    void icon(String s, float cx, float cy, float sz, float line, int color) { g.path(s, cx - sz / 2, cy - sz / 2, sz, line, color); }

    /** 柔和环境色多层弥散阴影（避免纯黑硬边矩形块与小封面下巴残留）。 */
    void softShadow(float x, float y, float a, float b, float r, int tint, float strength) {
        if (a <= 1f || b <= 1f || strength <= 0.01f) return;
        float sizeScale = Spring.clamp(Math.min(a, b) / 260f, 0.14f, 1.15f);
        int base = Spring.lerpColor(0xff0b0d14, tint, 0.24f);
        for (int i = 0; i < 4; i++) {
            float k = i + 1;
            float expand = k * 4.5f * sizeScale;
            float drop = (2.2f + k * 2.8f) * sizeScale;
            float alpha = (0.095f - i * 0.017f) * strength;
            g.fill(x - expand * 0.35f, y + drop, a + expand * 0.70f, b + expand * 0.45f,
                Math.min((a + expand * 0.70f) * 0.5f, r + expand * 0.5f), Spring.withAlpha(base, alpha));
        }
    }

    /** 通透液态玻璃：低不透明度烟熏底 + 对角折射亮棱 + 冷雾底边反光。 */
    void glass(float x, float y, float a, float b, float r, int light, int dark) {
        glass(x, y, a, b, r, light, dark, false);
    }
    void glass(float x, float y, float a, float b, float r, int light, int dark, boolean elevated) {
        if (a <= 0 || b <= 0) return;
        if (elevated) {
            float shR = Math.min(a, b) * 0.5f;
            g.fill(x + 2f, y + 6f, a - 4f, b + 1f, Math.min(r, shR), 0x1e070910);
            g.fill(x + 6f, y + 11f, a - 12f, b, Math.min(r, shR), 0x14070910);
        }
        // Preserve contrast on devices without hardware backdrop blur.
        if(b>130&&!frosted&&surface==sheetFx&&surface.values[2]>50)g.gradient(x,y,a,b,r,light,dark);
        else g.gradient(x,y,a,b,r,surface.glass(light),surface.glass(dark));
        if (elevated && b < 130) {
            // 顶部极淡液态反光膜（@野升设计 玻璃 UI 质感，不过曝、不发白）
            g.gradientDiag(x + 0.8f, y + 0.8f, a - 1.6f, b - 1.6f, Math.max(0f, r - 0.8f), 0x19ffffff, 0x03bfe2ff);
            g.edgeDiag(x + 1.1f, y + 1.1f, a - 2.2f, b - 2.2f, Math.max(0f, r - 1.1f), 0.75f, 0x26ffffff, 0x36dcecff);
        }
        g.edgeDiag(x + 0.35f, y + 0.35f, a - 0.7f, b - 0.7f, Math.max(0f, r - 0.35f),
            0.80f, elevated ? Theme.HAIRLINE_TOP : 0x34ffffff, Theme.HAIRLINE_BOT);
    }

    /** 通透折射选中胶囊（玻璃镜片质感）。 */
    void liquidCapsule(float x, float y, float a, float b, float r) {
        g.gradient(x, y, a, b, r, 0x30ffffff, 0x07ffffff);
        g.edgeDiag(x + 0.35f, y + 0.35f, a - 0.7f, b - 0.7f, Math.max(0f, r - 0.35f),
            0.70f, 0x8cffffff, 0x26dcecff);
    }

    void hairline(float x, float y, float width) {
        if (width > 0) g.fill(x, y, width, 0.6f, 0, Theme.HAIRLINE);
    }

    void round(float cx, float cy, float d) { glass(cx - d / 2, cy - d / 2, d, d, d / 2, 0x22ffffff, 0x12ffffff, false); }
    void round(float cx, float cy, float d, String key) {
        float sc = pressFactor(key);
        if (Math.abs(sc - 1f) > 0.002f) { g.save(); g.scale(sc, sc, cx, cy); round(cx, cy, d); g.restore(); }
        else round(cx, cy, d);
    }
    void wave(float x, float y, int col) {
        int[] lengths = {7, 15, 21, 12, 7};
        for (int i = 0; i < 5; i++) g.fill(x + i * 4.6f, y - lengths[i] * .5f, 2.6f, lengths[i], 1.3f, col);
    }

    private int palette(int[] colors,int tone,int from,int to) {
        int n=lib.deck.size();
        int target=adaptiveTone?to:colors[tone];
        int playingColor=Spring.lerpColor(from,target,bgMix);
        if(n==0)return playingColor;
        float pos=resolvedDeckPos(n);
        int base=(int)Math.floor(pos);
        int a=artIndex(lib.songs.get(lib.deck.get(wrapIndex(base,n))));
        int b=artIndex(lib.songs.get(lib.deck.get(wrapIndex(base+1,n))));
        int homeColor=Spring.lerpColor(colors[a],colors[b],pos-base);
        return Spring.lerpColor(homeColor,playingColor,resolvedPlayer());
    }
    int blendedSky(int tone){return palette(SKY,tone,bgFrom,bgTo);}
    int blendedGlow(int tone){return palette(GLOW,tone,glowFrom,glowTo);}

    float fullCoverSize() {
        float available = nav + 60 - top;
        return Math.max(204, Math.min(w - 52, available - 386));
    }

    void draw(Brush brush, float width, float height, float head, float foot) {
        g = brush; w = width; h = height; top = head; upper = 0; lower = h; hits.clear();
        nav = Navigation.barTop(h,foot); mini = Navigation.miniTop(nav);
        int n = lib.deck.size();
        int tone = artIndex(lib.now());
        int bgTop = tab == 0 ? blendedSky(tone) : tab==Navigation.SHELF?0xff111927:Theme.BG_VOID;
        int bgGlow = blendedGlow(tone);

        surface=homeFx;
        g.dockBlur=homeFx.blur();g.panelBlur=sheetFx.blur();
        float sOpen=resolvedSheet();
        String sName=activeSheet();
        frosted=sOpen>.03f&&!sName.isEmpty()&&g.beginBackdrop(w,h);
        float pRaw = rawPlayer();
        float pOpen = Spring.clamp(pRaw, 0f, 1f);
        float closeRecoil = pRaw < 0f ? Math.max(-0.08f, pRaw) : 0f;
        lens=!frosted&&w<=h&&pOpen<1&&g.beginDock(w,h,mini);
        if(pOpen<1){
        g.gradient(0, 0, w, h, 0, Spring.lerpColor(Theme.BG_VOID, bgTop, 0.80f), Theme.BG_VOID);
        if (tab == 0) {
            g.glow(w * .24f, top + 120, w * .92f, Spring.withAlpha(bgGlow, 0.20f));
        }

        }


        if (pOpen < 1 && w<=h) {
            float bgScale = 1f - Math.min(0.03f, pOpen * 0.03f);
            g.save();
            if (pOpen > 0) {
                g.translate(0, 12*pOpen);
                g.scale(bgScale, bgScale, w / 2, h / 2);
            }
            lower=contentBottom();
            if (tab == 0) home();
            else if (tab == 3) devices();
            else if(tab==Navigation.SHELF)shelf.draw(this);
            else browse();
            g.restore();
            lower=h;
            if(lens){
                g.gradient(0,mini-24,w,h-mini+24,0,0x1009090b,0xf509090b);
                g.endDock();
            }
            dock(foot, 1 - ramp(0,.22f,pOpen), closeRecoil);
            if(pOpen>0)g.fill(0,0,w,h,0,Spring.withAlpha(Theme.BG_VOID,.36f*pOpen));
        }
        surface=playerFx;
        if(w>h){hits.clear();widePlayer();}
        else if (pOpen > 0) drawMorphPlayer(pOpen);
        surface=sheetFx;
        if(frosted)g.endBackdrop();
        if (sOpen > 0.005f && !sName.isEmpty()) panel(sName, sOpen);

        float tAlpha = resolvedToastAlpha();
        if (!status.isEmpty() && tAlpha > 0.02f) {
            float ty = top + 72 - (1f - tAlpha) * 14f;
            g.saveAlpha(20, ty - 26, w - 40, 52, tAlpha);
            boolean cancelable = downloadRunningHint();
            glass(24, ty - 21, w - 48, 42, 21, 0xee1e1e24, 0xf2121216, true);
            if (cancelable) {
                left(status, 40, ty, 12.5f, true, Theme.TEXT_PRIMARY, w - 166);
                center(!downloadRunning||downloadPaused ? "继续" : "暂停", w - 98, ty, 12.5f, true, accent(), 44);
                hit(w - 122, ty - 21, 46, 42, "pauseDownload", "暂停或继续下载");
                center("取消", w - 52, ty, 12.5f, true, Theme.DANGER, 44);
                hit(w - 74, ty - 21, 48, 42, "cancelDownload", "取消下载");
            } else {
                center(status, w / 2, ty, 12.5f, true, Theme.TEXT_PRIMARY, w - 76);
            }
            g.restore();
        }
    }

    static float ramp(float start,float end,float p) {
        float t=Spring.clamp((p-start)/(end-start),0,1);
        return t*t*(3-2*t);
    }

    private void drawMorphPlayer(float p) {
        hits.clear();
        Song s=lib.now();
        int tone=artIndex(s);
        // The top rolls out first. The foot stays anchored a little longer.
        float rest=1-p, swell=sound.reduceMotion?0:4*p*rest*Math.min(1.48f,playerFx.shape());
        float x=14*rest*rest, y=mini*(rest-.105f*swell);
        float bottom=h-(h-mini-60)*(rest+.16f*swell);
        float width=w-2*x, height=bottom-y;
        float crown=Math.min(height*.49f,26*rest+38*swell);
        float heel=Math.min(height*.49f,26*rest+19*swell);
        float opacity=ramp(0,.14f,p);
        g.save();
        if(p<1)g.clipPlayer(x,y,w-x,bottom,10*swell,crown,heel);
        int sky=Spring.lerpColor(Theme.BG_VOID,blendedSky(tone),.90f);
        int glow=blendedGlow(tone);
        int tint=Spring.lerpColor(0xff252731,sky,p);
        g.gradient(x,y,width,height,0,Spring.withAlpha(tint,opacity),
            Spring.withAlpha(Spring.lerpColor(0xff181a22,Theme.BG_VOID,p),opacity));
        float dx=(float)Math.sin(ambientPhase)*w*.125f;
        float dy=(float)Math.cos(ambientPhase*.7f)*h*.06f;
        float spread=.65f+.35f*playerFx.blur();
        g.glow(x+width*.22f+dx,y+height*.28f+dy,width*.90f*spread,Spring.withAlpha(glow,.39f*p));
        g.glow(x+width*.88f-dx,y+height*.57f-dy,width*.74f*spread,Spring.withAlpha(glow,.34f*p));
        g.glow(x+width*.34f-dx,y+height*.87f,width*.61f,Spring.withAlpha(Theme.COVER_ACCENT[(tone+3)%4],.075f*p));
        float controls=ramp(.43f,.96f,p);
        if(controls>0){
            g.saveAlpha(x,y,width,height,controls);
            scene.controls(s,(1-controls)*Math.min(152,h*.18f));
            g.restore();
        }
        g.restore();
        scene.artwork(s,p,swell);
    }

    private boolean downloadRunningHint() {
        return downloadRunning || status.startsWith("下载中") || status.startsWith("已暂停")

            || status.startsWith("转码") || status.startsWith("正在读取歌单");
    }

    /** 极简克制顶栏：首页无多余加号，仅资料库保留唯一统一添加入口，全站右上角直达设置中心。 */
    void header(String name, boolean main) {
        Navigation.header(this,name,main);
    }

    void home() {
        header("", true);
        deckY = top + 76;
        coverW = w - 76;
        coverH = Math.min(coverW * 1.03f, Math.max(246, (mini - deckY) * .548f));
        float t = deckY - scroll + overscrollY;
        g.save(); upper = top + 60; g.clip(0, upper, w, contentBottom() - upper, 0);
        int n = lib.deck.size();
        float pos = resolvedDeckPos(n);
        int base = (int) Math.floor(pos);
        float frac = pos - (float) Math.floor(pos);
        int shownIdx = wrapIndex(Math.round(pos), n);

        for (int layer = Math.min(n - 1, 3); layer >= 0; layer--) {
            int deckIdx = wrapIndex(base + layer, n);
            int id = lib.deck.get(deckIdx);
            float effLevel = layer - frac;
            if (effLevel > 2.99f) continue;
            float detailAlpha = effLevel <= 0f ? 1f : Spring.clamp(1f - effLevel * 1.24f, 0f, 1f);
            boolean isPrimary = layer == 0;
            boolean applyPress = (effLevel <= 0.02f && effLevel > -0.98f && isPrimary) || (layer == 1 && frac > 0.55f);
            drawCard(id, t, effLevel, detailAlpha, applyPress, Math.abs(frac));
        }
        hit(20, t, w - 34, coverH, "deck", "打开推荐卡片");
        hit(coverW - 56, t + coverH - 76, 66, 66, "deckPlay", "播放或暂停推荐曲目");
        if (n > 1) hit(26 + coverW, t + 14, w - coverW - 28, coverH - 28, "nextCard", "下一张卡片");

        float dotsY = t + coverH + 20;
        int count = Math.min(n, 8), start = Math.max(0, shownIdx - count + 1);
        float totalDotsW = (count - 1) * 11f + 18f;
        float cX = (w - totalDotsW) / 2f;
        int acc = accent();
        for (int i = 0; i < count; i++) {
            int targetCard = (start + i) % n;
            float dist = (n > 1 && targetCard == wrapIndex(base, n)) ? frac
                : (n > 1 && targetCard == wrapIndex(base + 1, n)) ? 1f - frac
                : (n == 1 ? 0f : 1f);
            float active = Spring.clamp(1f - dist, 0f, 1f);
            float size = Spring.lerp(4.5f, 18f, active);
            g.fill(cX, dotsY - 2.25f, size, 4.5f, 2.25f, Spring.lerpColor(0x40ffffff, acc, active));
            hit(cX - 3, dotsY - 14, size + 6, 28, "card:" + targetCard, "查看第 " + (targetCard + 1) + " 张卡片");
            cX += size + 6.5f;
        }

        float y = dotsY + 38;
        y=collection.homeShelf(this,y,shownIdx);
        y+=16;
        if(!feed.isEmpty())y=collection.recommend(this,y);
        collection.banner(this,y);
        y+=90;
        if(lib.history.size()>3){
            left("更早播放",22,y,20,true,Theme.TEXT_PRIMARY,w-40);
            y+=20;
            int end=Math.min(9,lib.history.size());
            for(int i=3;i<end;i++){
                row(lib.history.get(i),y,"history",false,i+1<end);
                y+=66;
            }
        }
        maxScroll = Math.max(0, y + (scroll - overscrollY) - mini + 12);
        g.restore(); upper = 0;
    }

    /** 连续几何叠卡绘制：纯净大图、克制暗角文字、无限齿轮咬合无左缘残留。 */
    void drawCard(int id, float y, float effLevel, float detailAlpha, boolean applyPress, float dragAmt) {
        float out = effLevel < 0f ? -effLevel : 0f;
        if (out >= 0.96f) return;
        Song s = lib.songs.get(id);
        float backLevel = Math.max(0f, effLevel);
        float outEase = out * out * (3f - 2f * out);

        float a = coverW - backLevel * 11f;
        float b = coverH - backLevel * 28f;
        float x = 22f + backLevel * 30f - outEase * (w + 96f);
        float v = y + backLevel * 14f - out * 12f;
        float cx = x + a / 2f, cy = v + b / 2f;

        float sc = 1f - out * 0.06f;
        float rot = backLevel * 2.2f - out * 12f;
        float influence = Spring.clamp(1f-Math.abs(effLevel),0,1);
        if (influence>0) {
            sc *= Spring.lerp(1f,cardScale,influence);
            rot += cardTilt * influence;
        }

        g.save();
        if (Math.abs(sc - 1f) > 0.001f) g.scale(sc, sc, cx, cy);
        if (Math.abs(rot) > 0.02f) g.rotate(rot, cx, cy);

        float shadowLift = .95f - .4f*influence*Spring.clamp((1-cardScale)*32,0,1);
        softShadow(x, v, a, b, 22, Theme.COVER_GLOW[artIndex(s)], shadowLift);
        g.art(s.art, x, v, a, b, 22);
        if (backLevel > 0.01f) {
            g.fill(x, v, a, b, 22, Spring.withAlpha(0xff000000, Math.min(0.32f, backLevel * 0.16f)));
        }

        if (detailAlpha > 0.02f) {
            // 底部克制暗角渐变，直接承载干净排印，去掉塑料角标
            g.gradient(x, v + b * .44f, a, b * .56f, 22, 0x00000000, Spring.withAlpha(0xe609090c, detailAlpha));
            boolean useAlpha = detailAlpha < 0.97f;
            if (useAlpha) g.saveAlpha(x, v, a, b, detailAlpha);
            String eyebrow = (s.demo() ? (id==0?"随心听":Library.LABELS[id]) : "我的卡片") + "  ·  长按更换";
            left(eyebrow.toUpperCase(Locale.ROOT), x + 22, v + b - 84, 10.5f, true, 0xc0ffffff, a - 96);
            left(s.name, x + 22, v + b - 56, 26, true, Theme.TEXT_PRIMARY, a - 102);
            left(s.artist + (s.demo() ? "  ·  " + Library.MOODS[id] : ""), x + 22, v + b - 27, 13f, false, 0xc8ffffff, a - 98);

            float px = x + a - 44, py = v + b - 44;
            float pScale = applyPress ? pressFactor("deckPlay") : 1f;
            if (Math.abs(pScale - 1f) > 0.002f) { g.save(); g.scale(pScale, pScale, px, py); }
            g.fill(px - 23, py - 21, 46, 46, 23, 0x36000000);
            g.fill(px - 23, py - 23, 46, 46, 23, 0xf2f5f5f7);
            icon(id == lib.current && playing ? PAUSE : PLAY, px + .5f, py, 20, 0, 0xff0d0d11);
            if (Math.abs(pScale - 1f) > 0.002f) g.restore();
            if (useAlpha) g.restore();
        }
        g.edgeDiag(x + .35f, v + .35f, a - .7f, b - .7f, 22, 0.7f, 0x2effffff, 0x0affffff);
        g.restore();
    }

    void dock(float foot, float miniAlpha) {
        dock(foot, miniAlpha, 0f);
    }
    void dock(float foot, float miniAlpha, float closeRecoil) {
        Song s = lib.now();
        int acc = accent();
        float y = mini + 30;
        if(miniAlpha>.04f){
            g.glow(w*.2f+resolvedTabPill()*21,mini+61,154,Spring.withAlpha(acc,.115f*miniAlpha));
            g.glow(w*.92f,nav+20,129,Spring.withAlpha(blendedGlow(artIndex(s)),.13f*miniAlpha));
        }
        if (miniAlpha > 0.02f) {
            float fullScale = 1f + closeRecoil * 0.42f;
            float bounceY = -closeRecoil * 42f;
            g.saveAlpha(10, mini - 6, w - 20, 74, miniAlpha);
            if (Math.abs(bounceY) > 0.05f) g.translate(0, bounceY);
            if (Math.abs(fullScale - 1f) > 0.002f) g.scale(fullScale, fullScale, w / 2, y);
            // 准确嵌套圆角：外圆角 26 = 内封面圆角 18 + 内边距 8
            glass(14, mini, w - 28, 60, 26, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);

            float cleanSlide = Math.abs(trackSlide) < 0.005f ? 0f : trackSlide;
            float slidePx = cleanSlide * 92f;
            float slideAlpha = Spring.clamp(1f - Math.abs(cleanSlide) * 0.78f, 0.16f, 1f);
            g.save(); g.clip(18, mini + 4, w - 164, 52, 16);
            if (slideAlpha < 0.98f) g.saveAlpha(18, mini + 4, w - 164, 52, slideAlpha);
            g.translate(slidePx, 0);
            if(rawPlayer()<=0)g.art(s.art, 22, y - 22, 44, 44, 18);
            left(s.name, 78, y - 9, 14.5f, true, Theme.TEXT_PRIMARY, w - 210);
            left(s.artist, 78, y + 11, 11.5f, false, Theme.TEXT_SECONDARY, w - 210);
            if (slideAlpha < 0.98f) g.restore();
            g.restore();

            if(length>0&&position>0){
                float played=(w-80)*Spring.clamp(position/(float)length,0,1);
                g.fill(40,mini+58,w-80,1,1,0x18ffffff);
                g.fill(40,mini+58,played,1,1,Spring.withAlpha(acc,.72f));
            }
            hit(14, mini, w - 28, 60, "full", "展开播放器");
            for (int i = 0; i < 3; i++) {
                float cx = w - 130 + i * 44;
                String k = i==0?"like:"+lib.current:i==1?"toggle":"next";
                float ps = pressFactor(k);
                g.save(); g.scale(ps, ps, cx, y);
                if(i==1)transport(cx,y,22);
                else icon(i == 0 ? HEART : NEXT,
                    cx, y, i == 0 ? 20 : 22, i == 0 && !s.liked ? 1.75f : 0,
                    i == 0 && s.liked ? Theme.CORAL : Theme.TEXT_PRIMARY);
                g.restore();
                hit(cx - 22, mini, 44, 60, k, MINI_LABELS[i]);
            }
            g.restore();
        }

        // 更通透液态玻璃底栏（外圆角 31 = 内胶囊圆角 26 + 边距 5）
        glass(14, nav, w - 28, 62, 31, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
        float span = Navigation.span(w);
        float pillPos = resolvedTabPill();
        float speed=sound.reduceMotion?0:Spring.clamp(tabStretch,-14,14);
        float lift=sound.reduceMotion?0:Spring.clamp(tabLift,0,1);
        float stretch=Math.abs(speed)*1.5f;
        float px=Navigation.INSET+span*Spring.clamp(pillPos,0,Navigation.COUNT-1);
        float l=Math.max(17,px-4*lift-stretch*.5f-speed*.38f);
        float r=Math.min(w-17,px+span+4*lift+stretch*.5f-speed*.38f);
        float py=nav+5-3*lift+stretch*.06f,ph=52+4*lift-stretch*.12f;
        g.save();g.clip(l,py,r-l,ph,ph/2);
        g.gradientDiag(l,py,r-l,ph,ph/2,Spring.withAlpha(acc,.17f+lift*.16f),0x07ffffff);
        g.glow((l+r)/2+speed*2,py-5,span*.66f,Spring.withAlpha(0xffffffff,.14f+.26f*lift));
        g.restore();
        liquidCapsule(l,py,r-l,ph,ph/2);
        for (int i = 0; i < Navigation.COUNT; i++) {
            float x = Navigation.INSET + span * (i + .5f);
            float activeAmt = Math.max(0f, 1f - Math.abs(pillPos - i));
            int c = Spring.lerpColor(Theme.TEXT_TERTIARY, activeAmt > 0.5f ? acc : Theme.TEXT_PRIMARY, activeAmt);
            float ps = pressFactor(NAV_KEYS[i])*(1+lift*activeAmt*.085f);
            g.save(); g.scale(ps, ps, x, nav + 31);
            String symbol = NAV_ICONS[i];
            icon(symbol, x, nav + 22, 20, i == 0 && activeAmt > 0.55f ? 0 : i == 2 ? 2.3f : 1.85f, c);
            center(TABS[i], x, nav + 44, 10.5f, activeAmt > 0.5f, c, span);
            g.restore();
            hit(x - span / 2, nav, span, 62, NAV_KEYS[i], TABS[i]);
        }
    }

    void row(int id, float y, String kind, boolean option) {
        row(id, y, kind, option, true);
    }
    void row(int id, float y, String kind, boolean option, boolean divider) {
        float a = 22;
        if (y > lower || y + 66 < upper) return;
        Song s = lib.songs.get(id);
        boolean cur = id == lib.current && playing;
        String key = kind + ":" + id;
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 33);
        if (s.art < 0 && coverHook != null) coverHook.needSong(id);
        g.art(s.art, a, y + 9, 48, 48, 12);
        left(s.name, 82, y + 23, 15.2f, true, cur ? acc : Theme.TEXT_PRIMARY, w - 146);
        String desc = (s.artist.isEmpty() ? "未知歌手" : s.artist) + "  ·  " + s.sources() + (s.playable() ? "" : "  ·  仅清单");
        if(tab==2&&filter==4&&kind.equals("row"))desc=s.artist+"  ·  "+sizes.get(id);
        left(desc, 82, y + 45, 11.8f, false, Theme.TEXT_SECONDARY, w - 140);
        if (option) {
            boolean active = kind.equals("choose") ? lib.deck.contains(id) : selected.contains(id);
            g.edge(w - 50, y + 23, 20, 20, 10, 1.3f, active ? acc : Theme.TEXT_TERTIARY);
            if (active) {
                g.fill(w - 50, y + 23, 20, 20, 10, acc);
                icon(CHECK, w - 40, y + 33, 12, 2.2f, Theme.onAccent(acc));
            }
        } else if(kind.equals("queued")){
            for(int i=-1;i<=1;i++)g.fill(w-49,y+32+i*5,18,1.7f,1,Theme.TEXT_SECONDARY);
        } else if(tab==2&&filter==4&&kind.equals("row")){
            icon(X,w-40,y+33,16,1.6f,Theme.TEXT_SECONDARY);
        } else {
            icon(HEART, w - 40, y + 33, 18, s.liked ? 0 : 1.7f, s.liked ? Theme.CORAL : Theme.TEXT_TERTIARY);
        }
        g.restore();
        if (divider) hairline(82, y + 65.4f, w - 104);
        hit(a, y, w - 34, 66, key, s.name + " " + s.artist);
        if(kind.equals("queued"))hit(w-65,y,50,66,"moveQueue:"+queueRow,"拖动排序");
        else if(tab==2&&filter==4&&kind.equals("row"))hit(w-65,y,50,66,"removeOffline:"+id,"移除下载");
        else if (!option) hit(w - 64, y, 50, 66, "like:" + id, "喜欢 " + s.name);
    }

    void onlineRow(OnlineTrack t, String key, float y, boolean divider) {
        if (y > lower || y + 66 < upper || t == null) return;
        float sc = pressFactor(key);
        boolean isN = (t.origins & Library.NETEASE) != 0;
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 33);
        g.remoteArt(t.coverUrl, 22, y + 9, 48, 48, 12, isN ? 0xff461f29 : 0xff193a2e, 0xff141418, MUSIC);
        g.edgeDiag(22.35f, y + 9.35f, 47.3f, 47.3f, 12, 0.55f, 0x26ffffff, 0x08ffffff);
        boolean choosing=fusion.selecting&&key.startsWith("extTrack:");
        float textWidth=w-(choosing?146:190);
        left(t.title,82,y+23,15.2f,true,Theme.TEXT_PRIMARY,textWidth);
        String desc = (t.artist.isEmpty() ? "未知歌手" : t.artist) + "  ·  " + t.sourceLabel() + (t.vipOnly ? "  ·  会员" : "");
        left(desc,82,y+45,11.8f,false,Theme.TEXT_SECONDARY,textWidth);
        if(choosing){
            boolean tick=fusion.contains(t);
            g.edge(w-51,y+22,22,22,11,1.4f,tick?accent():Theme.TEXT_TERTIARY);
            if(tick){
                g.fill(w-51,y+22,22,22,11,accent());
                icon(CHECK,w-40,y+33,13,2,Theme.onAccent(accent()));
            }
        }else{
            boolean saved=savedKeys.contains(PlaylistMix.key(t));
            int color=saved?Theme.SUCCESS:accent();
            g.fill(w-98,y+18,30,30,15,Spring.withAlpha(color,.12f));
            icon(saved?CHECK:PLUS,w-83,y+33,16,2,color);
            icon(MORE,w-36,y+33,16,3.2f,SECOND);
        }
        g.restore();
        if (divider) hairline(82, y + 65.4f, w - 104);
        if(choosing){hit(20,y,w-40,66,"selectTrack:"+key.substring(9),(fusion.contains(t)?"取消选择 ":"选择 ")+t.title);return;}
        hit(22,y,w-129,66,key,t.title+" "+t.artist);
        hit(w-107,y,48,66,"quick"+key,"收藏 "+t.title+" 到本机歌单");
        hit(w-59,y,51,66,"more"+key,"更多操作");
    }

    void onlineRow(int idx, float y) {
        ArrayList<OnlineTrack> shown = filteredOnline();
        if (idx < 0 || idx >= shown.size()) return;
        onlineRow(shown.get(idx), "online:" + idx, y, idx < shown.size() - 1);
    }

    /** 紧凑 Grouped 歌单条目：外圆角 20 = 内封面圆角 10 + 边距 10；自动显示真实歌单封面。 */
    void groupedPlaylistRow(String iconPath, int tintTop, String coverUrl, int localArt, String title, String sub, String key, float y, boolean divider) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 32);
        if (localArt != Integer.MIN_VALUE) {
            g.art(localArt, 30, y + 10, 44, 44, 10);
        } else if (coverUrl != null && !coverUrl.isEmpty()) {
            g.remoteArt(coverUrl, 30, y + 10, 44, 44, 10, tintTop, 0xff141418, iconPath);
        } else {
            g.gradient(30, y + 10, 44, 44, 10, tintTop, 0xff141418);
            icon(iconPath, 52, y + 32, 18, 1.85f, Theme.TEXT_PRIMARY);
        }
        g.edgeDiag(30.35f, y + 10.35f, 43.3f, 43.3f, 10, 0.55f, 0x28ffffff, 0x08ffffff);
        left(title, 86, y + 23, 15.2f, true, Theme.TEXT_PRIMARY, w - 142);
        left(sub, 86, y + 43, 11.8f, false, Theme.TEXT_SECONDARY, w - 142);
        icon(RIGHT, w - 40, y + 32, 14, 2.0f, Theme.TEXT_TERTIARY);
        g.restore();
        if (divider) hairline(86, y + 63.4f, w - 116);
        hit(20, y, w - 40, 64, key, title);
    }

    /** 高对比主/次胶囊按钮（克制配色）。 */
    void button(float x, float y, float width, String label, String key, boolean active) {
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + 22);
        if (active) {
            g.fill(x, y, width, 44, 22, acc);
            center(label, x + width / 2, y + 22, 14f, true, Theme.onAccent(acc), width - 16);
        } else {
            glass(x, y, width, 44, 22, 0x20ffffff, 0x12ffffff, false);
            center(label, x + width / 2, y + 22, 14f, true, Theme.TEXT_PRIMARY, width - 16);
        }
        g.restore();
        hit(x, y, width, 44, key, label);
    }

    /** Bento 网格功能卡片（解决单调竖排一列按钮）。 */
    void bentoTile(float x, float y, float width, float height, String sym, String title, String sub,
                   int tintTop, String key, boolean primary) {
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + height / 2);
        if (primary) {
            g.fill(x, y, width, height, 18, acc);
            int fg = Theme.onAccent(acc);
            g.fill(x + 14, y + 14, 34, 34, 17, Spring.withAlpha(fg, 0.14f));
            icon(sym, x + 31, y + 31, 17, 1.9f, fg);
            left(title, x + 14, y + height - 34, 14.5f, true, fg, width - 24);
            if (!sub.isEmpty()) left(sub, x + 14, y + height - 16, 11f, false, Spring.withAlpha(fg, 0.72f), width - 24);
        } else {
            glass(x, y, width, height, 18, tintTop, 0x1414181e, false);
            g.fill(x + 14, y + 14, 34, 34, 17, 0x1effffff);
            icon(sym, x + 31, y + 31, 17, 1.85f, Theme.TEXT_PRIMARY);
            left(title, x + 14, y + height - 34, 14.5f, true, Theme.TEXT_PRIMARY, width - 24);
            if (!sub.isEmpty()) left(sub, x + 14, y + height - 16, 11f, false, Theme.TEXT_SECONDARY, width - 24);
        }
        g.restore();
        hit(x, y, width, height, key, title);
    }

    /** 紧凑横向快捷方块（例如 3-up / 4-up 工具栏）。 */
    void quickTile(float x, float y, float width, float height, String sym, String label, int iconColor, String key) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + height / 2);
        glass(x, y, width, height, 16, 0x20ffffff, 0x10ffffff, false);
        icon(sym, x + width / 2, y + height * 0.39f, 19, 1.8f, iconColor);
        center(label, x + width / 2, y + height * 0.73f, 11.5f, true, Theme.TEXT_PRIMARY, width - 8);
        g.restore();
        hit(x, y, width, height, key, label);
    }

    /** Apple Inset Grouped 设置行：标题 + 右侧当前值 / 开关 / 箭头。 */
    void settingsRow(float x, float y, float width, String title, String value, String key, boolean divider, boolean chevron) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + 25);
        left(title, x + 16, y + 25, 14.5f, false, Theme.TEXT_PRIMARY, width * 0.56f - 24);
        if (!value.isEmpty()) {
            right(value, x + width - (chevron ? 32 : 16), y + 25, 12.5f, false, Theme.TEXT_SECONDARY, width * 0.44f - (chevron ? 32 : 16));
        }
        if (chevron) icon(RIGHT, x + width - 19, y + 25, 13, 1.9f, Theme.TEXT_TERTIARY);
        g.restore();
        if (divider) hairline(x + 16, y + 49.4f, width - 32);
        hit(x, y, width, 50, key, title);
    }

    void toggleRow(float x, float y, float width, String title, boolean on, String key, boolean divider) {
        int acc = accent();
        left(title, x + 16, y + 25, 14.5f, false, Theme.TEXT_PRIMARY, width - 90);
        float sw = 42, sh = 24, sx = x + width - 16 - sw, sy = y + 13;
        g.fill(sx, sy, sw, sh, 12, on ? acc : 0x2cffffff);
        float knobX = on ? sx + sw - 21 : sx + 3;
        g.fill(knobX, sy + 3, 18, 18, 9, on ? Theme.onAccent(acc) : 0xfff5f5f7);
        if (divider) hairline(x + 16, y + 49.4f, width - 32);
        hit(x, y, width, 50, key, title);
    }

    private long cachedRev=-1;
    private String cachedQuery;
    private int cachedTab,cachedSource,cachedFilter,cachedSize;
    private ArrayList<Integer> cachedRows;
    ArrayList<Integer> browseItems() {
        if(tab==2&&filter==4)return offlineIds;
        if(cachedRows!=null&&cachedRev==lib.revision&&cachedTab==tab&&cachedSize==lib.songs.size()&&
            cachedSource==source&&cachedFilter==filter&&query.equals(cachedQuery))return cachedRows;
        cachedRev=lib.revision;cachedTab=tab;cachedSize=lib.songs.size();cachedSource=source;cachedFilter=filter;cachedQuery=query;
        ArrayList<Integer> ids = lib.shown(tab == 1 ? query : "", tab == 1 ? 0 : tab==3 ? 4 : filter);
        if (tab == 1 && source != 0) ids.removeIf(id -> (lib.songs.get(id).origins & source) == 0);
        return cachedRows=ids;
    }

    ArrayList<OnlineTrack> filteredOnline() {
        ArrayList<OnlineTrack> out = new ArrayList<>();
        if (tab != 1 || query.trim().isEmpty()) return out;
        for (OnlineTrack t : onlineResults) {
            if (source == Library.LOCAL) continue;
            if (source != 0 && (t.origins & source) == 0) continue;
            out.add(t);
        }
        return out;
    }

    ArrayList<ArtistInfo> filteredArtists() {
        ArrayList<ArtistInfo> out = new ArrayList<>();
        if (tab != 1 || query.trim().isEmpty() || source == Library.LOCAL) return out;
        for (ArtistInfo a : artistResults) {
            if (source != 0 && (a.origins & source) == 0) continue;
            out.add(a);
        }
        return out;
    }

    // Stable section numbers keep each fold independent of login state and filtering.
    final ArrayList<RemotePlaylist> qqSubscribed = new ArrayList<>();
    final PlaylistMix fusion=new PlaylistMix();
    static final String QUICK_NAME="跨平台收藏";
    String folderId="";
    float folderShift;
    private Playlist indexedFolder;
    private long folderRevision=-1;
    private int folderCount=-1;
    private final HashSet<String> savedKeys=new HashSet<>();

    Playlist folder(){
        Playlist p=lib.findPlaylist(folderId);
        if(p==null)for(Playlist candidate:lib.playlists)if(QUICK_NAME.equals(candidate.name))return candidate;
        return p;
    }
    Playlist cycleFolder(int delta){
        if(lib.playlists.isEmpty())return null;
        int i=lib.playlists.indexOf(folder());
        if(i<0)i=delta>0?-1:0;
        return lib.playlists.get(Math.floorMod(i+delta,lib.playlists.size()));
    }
    void indexFolder(){
        Playlist p=folder();
        int count=p==null?0:p.songIds.size();
        if(indexedFolder==p&&folderRevision==lib.revision&&folderCount==count)return;
        savedKeys.clear();indexedFolder=p;folderRevision=lib.revision;folderCount=count;
        if(p!=null)for(int id:p.songIds)if(id>=0&&id<lib.songs.size()){
            Song s=lib.songs.get(id);
            if(s.neteaseId>0)savedKeys.add("n:"+s.neteaseId);
            if(s.qqMid!=null&&!s.qqMid.isEmpty())savedKeys.add("q:"+s.qqMid);
        }
    }
    void folderBar(float y,boolean multi){
        indexFolder();
        float width=Math.min(w*.49f,202),x=w-20-width,cy=y+24;
        if(multi){
            left("＋ 跨歌单继续选",24,cy,13,true,accent(),x-30);
            hit(16,y,x-20,48,"moreLists","保留勾选并切换平台");
        }else{
            left("点 ＋ 存到本机",24,cy-8,12.5f,true,WHITE,x-30);
            left("滑动文件夹切换歌单",24,cy+9,11,false,SECOND,x-30);
        }
        String name=indexedFolder==null?QUICK_NAME:indexedFolder.name;
        glass(x,y+4,width,40,16,0x36293346,0x571a2233,true);
        icon("M 2 6 L 2 19 L 22 19 L 22 7 L 12 7 L 9 4 L 2 4 Z",x+21,cy,19,1.8f,accent());
        g.save();g.clip(x+36,y+5,width-56,38,0);
        left(name,x+36+folderShift,cy,13,true,WHITE,width-59);
        g.restore();
        icon(DOWN,x+width-14,cy,11,2,SECOND);
        hit(x,y,width,48,"folder","本机歌单 "+name+"，点按选择或滑动切换");
    }
    final Bookmarks bookmarks=new Bookmarks();
    int playlistPlatform, foldedPlaylists;
    private static final int[] GROUP_ORDER={5,0,1,2,3,4};
    private static final String[] PLATFORMS={"全部","本机","网易云","QQ 音乐"};
    private static final String[] GROUPS={"本机 · 自建","网易云 · 我创建","网易云 · 我收藏","QQ 音乐 · 我创建","QQ 音乐 · 我收藏","本机 · 收藏的歌单"};
    static final String[] GROUP_KEYS={"","nc","ns","qq","qs","saved"};
    List<RemotePlaylist> groupLists(int group){
        switch(group){
            case 1:return neteaseCreated;
            case 2:return neteaseSubscribed;
            case 3:return qqPlaylists;
            case 5:return bookmarks.items;
            default:return qqSubscribed;
        }
    }
    private boolean bound(int group){return group==0||group==5||(group<=2?neteaseBound:qqBound);}
    int groupCount(int group){
        if(group==0)return lib.playlists.size();
        return bound(group)?groupLists(group).size():0;
    }
    private boolean expanded(int group){return (foldedPlaylists&(1<<group))==0;}
    private float groupHeight(int group){
        if(group==5&&bookmarks.items.isEmpty())return 0;
        int platform=group==0||group==5?1:group<=2?2:3;
        if(playlistPlatform!=0&&platform!=playlistPlatform)return 0;
        if((group==2||group==4)&&!bound(group))return 0;
        return 44+(expanded(group)?Math.max(52,groupCount(group)*64f)+8:0);
    }
    private void playlistBrowser(float y){
        // 统一收藏空间：我的专辑 + 听歌日历收敛至此，去掉顶部与设置页重复入口
        float tileGap=10f,tw=(w-40-tileGap)/2f;
        quickTile(20,y,tw,54,STAR,"我的专辑 · "+albums.size()+" 张",accent(),"records");
        quickTile(20+tw+tileGap,y,tw,54,CALENDAR,"听歌日历 · "+collection.today(this),Theme.SUCCESS,"calendar");
        y+=66;
        float cell=(w-40)/4;
        for(int i=0;i<PLATFORMS.length;i++){
            float x=20+i*cell;
            boolean active=playlistPlatform==i;
            if(active)g.fill(x+2,y+1,cell-4,32,16,Spring.withAlpha(accent(),.15f));
            center(PLATFORMS[i],x+cell/2,y+17,13,active,active?accent():Theme.TEXT_SECONDARY,cell-6);
            hit(x,y-4,cell,42,"plPlatform:"+i,PLATFORMS[i]);
        }
        y+=42;
        if(fusion.size()>0){
            button(20,y,w-120,"融合预览 · "+fusion.size()+" 首","reviewMix",true);
            button(w-92,y,72,"清空","clearMix",false);
            y+=52;
        }
        float total=0;
        for(int i=0;i<GROUPS.length;i++)total+=groupHeight(i);
        maxScroll=Math.max(0,y+total+16-mini);
        scroll=Math.min(scroll,maxScroll);
        float curY=y-scroll+overscrollY;
        upper=y;g.save();g.clip(0,y,w,Math.max(1,contentBottom()-y),0);
        for(int group:GROUP_ORDER){
            float height=groupHeight(group);
            if(height==0)continue;
            float header=curY;
            curY+=height;
            if(curY<=upper||header>=contentBottom())continue;
            int count=groupCount(group);
            boolean open=expanded(group);
            boolean action=group==0||group==1||group==3;
            if(header+44>upper){
                String label=GROUPS[group]+(bound(group)?"  "+count:"");
                icon(open?DOWN:RIGHT,33,header+22,13,2,Theme.TEXT_SECONDARY);
                left(label,49,header+22,13,true,Theme.TEXT_PRIMARY,w-(action?142:72));
                hit(20,header,w-(action?110:40),44,"plFold:"+group,(open?"收起":"展开")+label);
                if(action){
                    String title=group==0?"新建":!bound(group)?"绑定":extLoading?"同步中":"刷新";
                    right(title,w-25,header+22,13,true,accent(),66);
                    hit(w-90,header,70,44,group==0?"newPlaylist":bound(group)?"refreshExtPl":"accounts",title);
                }
            }
            if(!open)continue;
            float base=header+44;
            if(count==0){
                String msg=group==0?"新建歌单，收进喜欢的歌曲":!bound(group)?"绑定账号后同步歌单":
                    extLoading?"正在同步歌单…":group%2==0?"暂未收到收藏歌单":"暂未收到创建的歌单";
                glass(20,base,w-40,52,18,Theme.SURFACE_CARD,0x0c141418,false);
                center(msg,w/2,base+26,13,false,Theme.TEXT_SECONDARY,w-64);
                if(group==0||!bound(group))hit(20,base,w-40,52,group==0?"newPlaylist":"accounts",msg);
                continue;
            }
            // Keep canvas coordinates bounded even for thousands of rows.
            float start=Math.max(upper-24,base), end=Math.min(contentBottom()+24,base+count*64f);
            if(end<=start)continue;
            glass(20,start,w-40,end-start,20,Theme.SURFACE_CARD,0x0c141418,false);
            for(int i=Math.max(0,(int)((upper-base)/64));i<count&&base+i*64<contentBottom();i++){
                float rowY=base+i*64f;
                if(group==0){
                    Playlist p = lib.playlists.get(i);
                    String coverUrl = "";
                    int localArt = Integer.MIN_VALUE;
                    if (!p.songIds.isEmpty()) {
                        int firstId = p.songIds.get(0);
                        if (firstId >= 0 && firstId < lib.songs.size()) {
                            Song firstSong = lib.songs.get(firstId);
                            if (firstSong.art >= 0) localArt = firstSong.art;
                            else if (firstSong.coverUrl != null && !firstSong.coverUrl.isEmpty()) coverUrl = firstSong.coverUrl;
                            else {localArt=-1-firstId;if(coverHook!=null)coverHook.needSong(firstId);}
                        }
                    }
                    groupedPlaylistRow(LIB, 0xff2b364a, coverUrl, localArt, p.name, p.songIds.size() + " 首  ·  自建歌单",
                        "pl:" + p.id, rowY, i < lib.playlists.size() - 1);
                }else{
                    RemotePlaylist rp=groupLists(group).get(i);
                    String sub=(rp.trackCount>0?rp.trackCount+" 首":"曲数未知");
                    if(group==5)sub=rp.platform.label+"  ·  "+sub+(rp.syncedAt==0?"":"  ·  "+java.time.Instant.ofEpochMilli(rp.syncedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().toString().substring(5,16).replace('T',' ')+" 同步");
                    else if(rp.subscribed&&!rp.creator.isEmpty())sub+="  ·  "+rp.creator;
                    groupedPlaylistRow(MUSIC,group<3?0xff5a2430:0xff1c4a3a,rp.coverUrl,Integer.MIN_VALUE,
                        rp.name,sub,"extPl:"+GROUP_KEYS[group]+":"+i,rowY,i<count-1);
                }
            }
        }
        g.restore();upper=0;
    }

    void browse() {
        header(tab==1?"搜索":"我的", false);
        float y = top + 68;
        if (tab == 1) {
            glass(20, y, w - 40, 46, 23, 0x20ffffff, 0x12ffffff, false);
            icon(FIND, 44, y + 23, 18, 1.8f, Theme.TEXT_SECONDARY);
            if (!editing) left(query.isEmpty() ? "搜索歌曲、歌手（本地 / 网易云 / QQ）" : query, 66, y + 23, 14f, false, query.isEmpty() ? Theme.TEXT_TERTIARY : Theme.TEXT_PRIMARY, w - 118);
            hit(20, y, w - 40, 46, "input", "输入搜索内容");
            if (!query.isEmpty()) { icon(X, w - 42, y + 23, 16, 1.9f, Theme.TEXT_SECONDARY); hit(w - 65, y, 45, 46, "clear", "清空"); }
            y += 58;
            int[] masks = {0, Library.NETEASE, Library.QQ, Library.LOCAL};
            String[] labels = {"全部", "网易云", "QQ 音乐", "本地"};
            float step = (w - 40) / 4f;
            for (int i = 0; i < 4; i++) {
                float x = 20 + step * i;
                boolean chosen = masks[i] == source;
                if (chosen) liquidCapsule(x, y, step, 34, 17);
                center(labels[i], x + step / 2, y + 17, 13, chosen, chosen ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, step);
                hit(x, y - 2, step, 38, "source:" + masks[i], labels[i]);
            }
            y += 50;
            if(query.trim().isEmpty()){
                int rows=(recentQueries.size()+1)/2, recent=Math.min(5,lib.history.size());
                maxScroll=Math.max(0,y+(rows==0?0:42+rows*46)+(recent==0?0:30+recent*66)-lower+20);
                upper=y-14;g.save();g.clip(0,upper,w,Math.max(1,lower-upper),0);
                scroll=Math.min(scroll,maxScroll);
                float pos=y+8-scroll+overscrollY;
                if(rows>0){
                    left("搜索历史",22,pos,16,true,Theme.TEXT_PRIMARY,w-110);
                    right("清空",w-22,pos,13,false,Theme.TEXT_SECONDARY,64);
                    hit(w-84,pos-22,76,44,"forgetQueries","清空搜索历史");
                    float width=(w-52)/2;
                    for(int i=0;i<recentQueries.size();i++){
                        float x=22+(i%2)*(width+8),t=pos+24+(i/2)*46;
                        g.fill(x,t,width,36,18,0x12ffffff);
                        left(recentQueries.get(i),x+14,t+18,13,false,Theme.TEXT_SECONDARY,width-28);
                        hit(x,t-2,width,42,"recentQuery:"+i,recentQueries.get(i));
                    }
                    pos+=42+rows*46;
                }
                if(recent>0){
                    left("最近播放",22,pos,16,true,Theme.TEXT_PRIMARY,w-44);
                    for(int i=0;i<recent;i++)row(lib.history.get(i),pos+22+i*66,"history",false,false);
                }else if(rows==0&&y+72<lower){
                    center("输入歌名或歌手开始搜索",w/2,y+50,14,false,Theme.TEXT_SECONDARY,w-44);
                }
                g.restore();upper=0;
                return;
            }
            String st = onlineStatus.isEmpty() ? "同步检索网易云与 QQ 音乐（歌曲 + 歌手，离线可用）" : onlineStatus;
            left(st, 22, y, 11.5f, false, Theme.TEXT_TERTIARY, w - 44);
            y += 18;

            ArrayList<Integer> localIds = browseItems();
            ArrayList<OnlineTrack> online = filteredOnline();
            ArrayList<ArtistInfo> artists = filteredArtists();
            if(!online.isEmpty()){folderBar(y,false);y+=54;}
            upper = y; g.save(); g.clip(0, y, w, Math.max(1, contentBottom() - y), 0);
            float artistBlockH = artists.isEmpty() ? 0f : 92f;
            float totalH = artistBlockH + localIds.size() * 66f + (online.isEmpty() ? 0f : 30f + online.size() * 66f);
            maxScroll = Math.max(0, totalH + y - lower + 18);
            scroll = Math.min(scroll, maxScroll);
            float curY = y - scroll + overscrollY;
            if (!artists.isEmpty()) {
                left("歌手  ·  双平台聚合", 22, curY + 12, 12.5f, true, Theme.TEXT_SECONDARY, w - 44);
                curY += 26;
                float chipGap = 10f, chipW = Math.min(138f, (w - 44 - chipGap * 2) / 2.25f);
                int showCount = Math.min(artists.size(), 4);
                float cx = 22;
                for (int i = 0; i < showCount; i++) {
                    ArtistInfo ai = artists.get(i);
                    float cw = chipW;
                    if (cx + cw > w - 12 && i >= 2) break;
                    glass(cx, curY, cw, 54, 18, 0x22ffffff, 0x1014181e, false);
                    g.remoteArt(ai.avatarUrl, cx + 8, curY + 8, 38, 38, 19,
                        (ai.origins & Library.NETEASE) != 0 ? 0xff461f29 : 0xff193a2e, 0xff141418, USER);
                    left(ai.name, cx + 52, curY + 20, 13f, true, Theme.TEXT_PRIMARY, cw - 60);
                    boolean dual = (ai.origins & (Library.NETEASE | Library.QQ)) == (Library.NETEASE | Library.QQ);
                    left(dual ? "双平台" : ((ai.origins & Library.NETEASE) != 0 ? "网易云" : "QQ"),
                        cx + 52, curY + 37, 10.5f, false, dual ? accent() : Theme.TEXT_TERTIARY, cw - 60);
                    hit(cx, curY, cw, 54, "artist:" + i, "查看歌手 " + ai.name);
                    cx += cw + chipGap;
                }
                curY += 66;
            }
            for(int i=Math.max(0,(int)((upper-curY)/66));i<localIds.size() && curY+i*66<lower;i++)
                row(localIds.get(i),curY+i*66,"row",false,i<localIds.size()-1);
            curY+=localIds.size()*66;
            if (!online.isEmpty()) {
                left("在线歌曲", 22, curY + 14, 12.5f, true, Theme.TEXT_SECONDARY, w - 44);
                curY += 30;
                for(int i=0;i<online.size();i++){onlineRow(online.get(i),"online:"+i,curY,i<online.size()-1);curY+=66;}
            }
            if (localIds.isEmpty() && online.isEmpty() && artists.isEmpty()) {
                center("没有找到相关歌曲或歌手", w / 2, y + 64, 17, true, Theme.TEXT_PRIMARY, w - 50);
                center(source==Library.LOCAL?"试试其他关键词或切换音源":"输入歌名或歌手名，同时搜索网易云与 QQ 音乐", w / 2, y + 98, 13, false, Theme.TEXT_TERTIARY, w - 35);
            }
            g.restore(); upper = 0;
            return;
        }

        String[] actions={"queue","downloads","devices","calendar"};
        String[] symbols={LIST,DOWN,DEVICE,CALENDAR};
        String[] names={"播放队列","下载管理","设备","听歌日历"};
        float cell=(w-40)/4;
        for(int i=0;i<4;i++){
            float x=20+i*cell;
            icon(symbols[i],x+cell/2,y+14,20,1.8f,Theme.TEXT_PRIMARY);
            center(names[i],x+cell/2,y+40,12,false,Theme.TEXT_SECONDARY,cell-2);
            hit(x,y-4,cell,56,actions[i],names[i]);
        }
        y+=66;
        // 资料库：全部 / 喜欢 / 歌单 / 本地
        String[] f = {"全部", "喜欢", "歌单", "本地", "离线"};
        float unit = (w - 40) / f.length;
        glass(20, y, w - 40, 40, 20, 0x16ffffff, 0x0cffffff, false);
        float fp = resolvedFilterPill();
        liquidCapsule(20 + fp * unit + 3, y + 3, unit - 6, 34, 17);
        for (int i = 0; i < f.length; i++) {
            float x = 20 + i * unit;
            float amt = Math.max(0f, 1f - Math.abs(fp - i));
            center(f[i], x + unit / 2, y + 20, 13.5f, amt > 0.5f, Spring.lerpColor(Theme.TEXT_SECONDARY, Theme.TEXT_PRIMARY, amt), unit);
            hit(x, y, unit, 40, "filter:" + i, f[i]);
        }
        y += 56;

        if (filter == 2) {
            playlistBrowser(y);
            return;
        }

        ArrayList<Integer> ids = browseItems();
        upper = y; g.save(); g.clip(0, y, w, Math.max(1, contentBottom() - y), 0);
        maxScroll = Math.max(0, 66 * ids.size() + y - lower + 18);
        scroll = Math.min(scroll, maxScroll);
        float base = y - scroll + overscrollY;
        int begin = Math.max(0, (int) ((y - base) / 66));
        for (int k = begin; k < ids.size() && base + k * 66 < contentBottom(); k++) row(ids.get(k), base + k * 66, "row", false, k < ids.size() - 1);
        if (ids.isEmpty()) {
            center("这里还没有歌曲", w / 2, y + 64, 17, true, Theme.TEXT_PRIMARY, w - 50);
            center(filter==4?"播放页点「…」选择下载缓存":filter == 1 ? "点爱心把喜欢的歌收在一起" : "点右上角 ＋ 添加音频、歌单或歌词", w / 2, y + 98, 13, false, Theme.TEXT_TERTIARY, w - 35);
        }
        g.restore(); upper = 0;
    }

    /** 极简硬件风设备传输页（去除卡通随身听图形与大蓝块按钮）。 */
    void devices() {
        header("设备", false);
        float y = top + 74 - scroll + overscrollY;
        upper = top + 60; g.save(); g.clip(0, upper, w, contentBottom() - upper, 0);
        ArrayList<Integer> items = browseItems();
        int acc = accent();

        glass(20, y, w - 40, 142, 22, 0x22ffffff, 0x10141418, true);
        // 右侧克制的金属同心圆盘徽章（替代卡通 iPod）
        float dx = w - 76, dy = y + 71;
        g.fill(dx - 38, dy - 38, 76, 76, 38, 0x16ffffff);
        g.edge(dx - 38, dy - 38, 76, 76, 38, 0.8f, 0x36ffffff);
        g.edge(dx - 24, dy - 24, 48, 48, 24, 0.8f, 0x22ffffff);
        g.fill(dx - 11, dy - 11, 22, 22, 11, 0x28ffffff);
        g.edge(dx - 11, dy - 11, 22, 22, 11, 0.7f, 0x44ffffff);

        left("随身听导出", 40, y + 36, 19, true, Theme.TEXT_PRIMARY, w - 164);
        left(items.isEmpty() ? "连接 OTG 播放器后选择目录" : "已就绪 " + items.size() + " 首标准 MP3", 40, y + 68, 13, false, Theme.TEXT_SECONDARY, w - 164);
        left("同名跳过  ·  兼容设备可断点续传", 40, y + 104, 11.5f, false, Theme.TEXT_TERTIARY, w - 164);
        y += 164;

        // 2-up 快捷操作栏（取代单调单列）
        float bw = (w - 50) / 2f;
        if (items.isEmpty()) {
            bentoTile(20, y, bw, 90, MUSIC, "导入本地 MP3", "从文件选择器多选", 0x22ffffff, "audio", true);
            bentoTile(30 + bw, y, bw, 90, PLUS, "歌单下载转码", "导出标准 MP3", 0x1cffffff, "playlist", false);
            y += 110;
        } else {
            left("可传输曲目", 24, y + 12, 12.5f, true, Theme.TEXT_SECONDARY, w - 130);
            right(selected.size() == items.size() ? "取消全选" : "全选", w - 24, y + 12, 12.5f, true, acc, 76);
            hit(w - 98, y - 6, 84, 34, "selectAll", "全选");
            y += 30;
            button(20, y, w - 40, "选择目标文件夹  ·  " + selected.size() + " 首", "transfer", !selected.isEmpty());
            y += 58;
            for(int i=Math.max(0,(int)((upper-y)/66));i<items.size()&&y+i*66<lower;i++)
                row(items.get(i),y+i*66,"select",true,i<items.size()-1);
            y+=items.size()*66;
        }
        maxScroll = Math.max(0, y + (scroll - overscrollY) - mini + 40);
        g.restore(); upper = 0;
    }

    float wideTools=1f;
    void widePlayer(){WidePlayer.draw(this);}
    final PlayerScene scene=new PlayerScene(this);
    void panel(String name, float open) {
        hits.clear(); lower = h;
        float cl = Spring.clamp(open, 0f, 1f);
        g.fill(0, 0, w, h, 0, Spring.withAlpha(0xff000000, (frosted?.26f:.5f) * cl));
        boolean custom = name.equals("custom"), queue = name.equals("queue"), quality = name.equals("quality");
        boolean playlistView = name.equals("playlistView"), onlineAction = name.equals("onlineAction");
        boolean pickPlaylist = name.equals("pickPlaylist"), extPlaylist = name.equals("extPlaylist");
        boolean settings = name.equals("settings"), downloads = name.equals("downloads"), artist = name.equals("artist");
        Playlist activePl = playlistView ? lib.findPlaylist(activePlaylistId) : null;
        ArrayList<Integer> items = new ArrayList<>();
        if (custom) { for (int i = 0; i < lib.songs.size(); i++) if (lib.songs.get(i).playable()) items.add(i); }
        if (queue) items=lib.queue;
        if (playlistView && activePl != null) items=activePl.songIds;

        float foot = h - nav - 70;
        float wanted;
        if(shelf.isPanel(name))wanted=shelf.panelHeight(name);
        else if(collection.handles(name))wanted=h-top-44;
        else if (name.equals("sound")) wanted = 760;
        else if (quality) wanted = 514;
        else if (onlineAction) wanted = 456;
        else if (artist) wanted = h - top - 52;
        else if (pickPlaylist) wanted = Math.min(480, 178 + 86 * ((lib.playlists.size() + 2) / 2));
        else if (settings) wanted = h - top - 52;
        else if (downloads) wanted = Math.min(h - top - 64, 210 + 70 * Math.max(2, downloadQueue.items.size()));
        else if (extPlaylist) wanted = extTracksLoading?h-top-72:Math.min(h - top - 72, 320 + 66 * Math.max(2, activeExtPlaylist == null ? 2 : activeExtPlaylist.tracks.size()));
        else if (queue || custom || playlistView) wanted = 176 + 66 * Math.max(1, items.size());
        else wanted = 456; // import 统一添加中心（2×2 Bento + 2-up CSV + 2 行入口）

        float targetY = Math.max(top + 34, h - foot - wanted);
        sheetY = targetY;
        float slideOffset = (1f - open) * (h - targetY + 36f);
        float warp=sound.reduceMotion?0:4*open*Math.max(0,1-open)*sheetFx.shape();
        hit(0, 0, w, targetY, "dismiss", "关闭");

        g.save();
        g.translate(0, slideOffset);
        if(warp>0)g.scale(1-.016f*warp,1+.012f*warp,w/2,h);
        float y = targetY;
        glass(0, y, w, h - y + 40, 28,frosted?0x66182132:0xde141721,frosted?0x9e0a0f1b:0xee0e1019,true);
        g.edgeDiag(.6f,y+.6f,w-1.2f,h-y+36,28,1.1f,0x68ffffff,0x0cffffff);
        g.fill(w / 2 - 18, y + 10, 36, 4, 2, 0x48ffffff);
        String title = shelf.isPanel(name)?shelf.title(name):collection.handles(name)?collection.title(name):custom ? "更换首页卡片"
            : queue ? "播放队列"
            : name.equals("sound") ? "听感与输出" : quality ? "音质与菜单"
            : artist ? (activeArtist == null || activeArtist.name.isEmpty() ? "歌手主页" : activeArtist.name)
            : onlineAction ? (pendingOnlineTrack == null ? "歌曲" : pendingOnlineTrack.title)
            : pickPlaylist ? "添加到歌单"
            : settings ? "设置"
            : downloads ? "下载队列"
            : extPlaylist ? (activeExtPlaylist == null ? "外部歌单" : activeExtPlaylist.name)
            : playlistView ? (activePl == null ? "歌单" : activePl.name)
            : "添加与导入";
        left(title, 24, y + 46, 20, true, Theme.TEXT_PRIMARY, w - (extPlaylist?164:140));
        if(extPlaylist){
            right(fusion.selecting?"完成":"多选",w-73,y+46,14,true,accent(),59);
            hit(w-135,y+23,70,46,"selectMode",fusion.selecting?"退出多选":"多选融合");
        }
        if (custom) {
            right("＋ 本地", w - 68, y + 46, 13.5f, true, accent(), 72);
            hit(w - 134, y + 24, 72, 44, "addCard", "添加本地音乐卡片");
        }
        round(w - 38, y + 46, 32, "dismiss"); icon(X, w - 38, y + 46, 14, 1.9f, Theme.TEXT_SECONDARY);
        hit(w - 64, y + 22, 52, 48, "dismiss", "关闭");
        y += 80;

        if(shelf.isPanel(name))shelf.panel(this,name,y,foot);
        else if(collection.handles(name))collection.draw(this,name,y,foot);
        else if(name.equals("sound"))audio.draw(this,y,foot);
        else if (onlineAction && pendingOnlineTrack != null) {
            OnlineTrack ot = pendingOnlineTrack;
            boolean isN = (ot.origins & Library.NETEASE) != 0;
            // 外圆角 20 = 内封面圆角 11 + 内边距 9
            glass(20, y - 4, w - 40, 66, 20, isN ? 0x265a2430 : 0x221c4a3a, 0x0c141418, false);
            g.remoteArt(ot.coverUrl, 29, y + 5, 48, 48, 11, isN ? 0xff6e2838 : 0xff1c5240, 0xff141418, MUSIC);
            left(ot.title, 90, y + 19, 15.5f, true, Theme.TEXT_PRIMARY, w - 122);
            left((ot.artist.isEmpty() ? "未知歌手" : ot.artist) + "  ·  " + ot.sourceLabel() + (ot.vipOnly ? "  ·  会员" : ""),
                90, y + 41, 12f, false, Theme.TEXT_SECONDARY, w - 122);

            float cy = y + 78;
            float bw = (w - 50) / 2f;
            button(20, cy, bw + 34, "立即播放 · 自动换源", "oaPlay", true);
            button(w - 20 - (bw - 34), cy, bw - 34, "查看歌手", "oaArtist", false);
            cy += 58;
            // 统一 12dp 等距 3-up 横排快捷方块
            float gap = 12f, tw = (w - 40 - gap * 2) / 3f;
            quickTile(20, cy, tw, 68, HEART, "收藏喜欢", Theme.CORAL, "oaLike");
            quickTile(20 + tw + gap, cy, tw, 68, LIB, "加入歌单", Theme.TEXT_PRIMARY, "oaPlaylist");
            quickTile(20 + (tw + gap) * 2, cy, tw, 68, ADD, "缓存此曲", Theme.TEXT_PRIMARY, "oaCache");
            cy += 92;
            // 4 段单曲偏好音源选择器（真实反映当前歌曲偏好）
            left("此曲优先音源", 24, cy + 8, 11.5f, true, Theme.TEXT_TERTIARY, w - 48);
            cy += 22;
            String[] sl = {"自动", "本地", "网易云", "QQ"};
            int[] sv = {0, Library.LOCAL, Library.NETEASE, Library.QQ};
            int curPref = 0;
            for (Song item : lib.songs) {
                if ((ot.neteaseId > 0 && item.neteaseId == ot.neteaseId) || (!ot.qqMid.isEmpty() && ot.qqMid.equals(item.qqMid))) {
                    curPref = item.preferredSource;
                    break;
                }
            }
            float sw = (w - 40) / 4f;
            glass(20, cy, w - 40, 38, 19, 0x16ffffff, 0x0cffffff, false);
            for (int i = 0; i < 4; i++) {
                float sx = 20 + i * sw;
                boolean active = sv[i] == curPref;
                if (active) liquidCapsule(sx + 3, cy + 3, sw - 6, 32, 16);
                center(sl[i], sx + sw / 2, cy + 19, 12.5f, active, active ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, sw);
                hit(sx, cy, sw, 38, "oaSrc:" + sv[i], sl[i]);
            }
        } else if (quality) {
            upper=y-12;lower=h-foot-10;
            sheetMax=Math.max(0,y+418-lower);g.save();g.clip(0,upper,w,Math.max(1,lower-upper),0);
            y-=Math.min(sheetMax,sheetScroll);
            int acc = accent();
            left(details.isEmpty() ? "选择音质后立即尝试，缺档逐级回退" : "当前  ·  " + QualityPlan.NAMES[actualTier] + "  ·  " + details,
                24, y - 4, 12f, false, Theme.TEXT_SECONDARY, w - 48);
            y += 18;
            // 3-up 横排音质卡片（醒目选中边框 + 右下角勾选徽标）
            String[] tiers = {"HD", "无损", "Hi-Res"};
            String[] subs = {"256k+ 有损", "FLAC / ALAC", "24bit · 48k+"};
            float gap = 12f, tw = (w - 40 - gap * 2) / 3f;
            for (int i = 0; i < 3; i++) {
                boolean active = lib.prefer == i + 1;
                float tx = 20 + i * (tw + gap);
                if (active) {
                    g.fill(tx, y, tw, 82, 18, Spring.withAlpha(acc, 0.22f));
                    g.edge(tx + 0.75f, y + 0.75f, tw - 1.5f, 80.5f, 18, 1.5f, acc);
                    g.fill(tx + tw - 22, y + 8, 14, 14, 7, acc);
                    icon(CHECK, tx + tw - 15, y + 15, 8.5f, 2.0f, Theme.onAccent(acc));
                } else {
                    glass(tx, y, tw, 82, 18, 0x1effffff, 0x0effffff, false);
                }
                center(tiers[i], tx + tw / 2, y + 32, 16, true, active ? acc : Theme.TEXT_PRIMARY, tw - 12);
                center(subs[i], tx + tw / 2, y + 56, 10.5f, false, active ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, tw - 10);
                hit(tx, y, tw, 82, "tier:" + (i + 1), tiers[i]);
            }
            y += 98;
            // 播放菜单快捷操作：直接下载缓存本曲 / 加入歌单 / 导入歌词
            String dlLabel = currentCaching ? "缓存中…" : (currentLocal ? "已在本地" : (currentCached ? "已缓存" : "下载缓存"));
            String dlIcon = currentLocal || currentCached ? CHECK : ADD;
            int dlCol = currentLocal || currentCached ? Theme.SUCCESS : (currentCaching ? acc : Theme.TEXT_PRIMARY);
            quickTile(20, y, tw, 66, dlIcon, dlLabel, dlCol, "cacheCurrent");
            quickTile(20 + tw + gap, y, tw, 66, LIB, "加入歌单", Theme.TEXT_PRIMARY, "addCurrentPlaylist");
            quickTile(20 + (tw + gap) * 2, y, tw, 66, MUSIC, "导入歌词", Theme.TEXT_PRIMARY, "importLyrics");
            y += 82;
            glass(20, y, w - 40, 100, 18, Theme.SURFACE_CARD, 0x0c141418, false);
            settingsRow(20, y, w - 40, "全局音源顺序", sourceOrderLabel(globalSourceOrder), "cycleSourceOrder", true, true);
            toggleRow(20, y + 50, w - 40, "跳过无法播放的歌曲", sound.skip, "audioSkip", false);
            settingsRow(20,y+104,w-40,"我的专辑",albums.contains(CollectionView.key(lib.now()))?"已收藏 · 查看":"＋ 收进唱片架","saveAlbum",true,true);
            settingsRow(20,y+154,w-40,"播放与歌词",sourceLabel,"playOptions",false,true);
            g.restore();upper=0;lower=h;
        } else if (pickPlaylist) {
            // 2 列 Bento 歌单选择网格
            upper = y; lower = h - foot - 10;
            int totalTiles = 1 + lib.playlists.size();
            int rows = (totalTiles + 1) / 2;
            sheetMax = Math.max(0, y + rows * 84 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
            float base = y - Math.min(sheetMax, sheetScroll);
            float gap = 10f, tw = (w - 40 - gap) / 2f;
            bentoTile(20, base, tw, 74, PLUS, "新建歌单", "创建并自动加入", 0x20ffffff, "newPlaylist", true);
            for (int i = 0; i < lib.playlists.size(); i++) {
                Playlist p = lib.playlists.get(i);
                int slot = i + 1;
                float tx = 20 + (slot % 2) * (tw + gap);
                float ty = base + (slot / 2) * 84;
                boolean has = pendingPickSongIdx >= 0 && p.songIds.contains(pendingPickSongIdx);
                bentoTile(tx, ty, tw, 74, has ? CHECK : LIB, p.name, p.songIds.size() + " 首歌曲",
                    has ? 0x2effffff : 0x1cffffff, "pickPl:" + p.id, false);
            }
            g.restore(); upper = 0; lower = h;
        } else if (settings) {
            drawSettingsBody(y, foot);
        } else if (artist) {
            drawArtistBody(y, foot);
        } else if (downloads) {
            drawDownloadsBody(y, foot);
        } else if (extPlaylist && activeExtPlaylist != null) {
            RemotePlaylist rp = activeExtPlaylist;
            String count=rp.tracks.size()+" 首";
            if(extTracksLoading)count=rp.trackCount>rp.tracks.size()?"已载入 "+rp.tracks.size()+" / "+rp.trackCount:"正在载入 · "+count;
            else if(extRetry)count="中断 · "+count;
            left(rp.platform.label+"  ·  "+count,24,y-6,12,false,Theme.TEXT_SECONDARY,w-(extRetry?128:48));
            if(extRetry){
                right("重试",w-26,y-6,13,true,accent(),64);
                hit(w-92,y-23,72,36,"retryTracks","重新同步歌单");
            }
            y += 14;
            float bw = (w - 50) / 2f;
            if(fusion.selecting){
                button(20,y,bw,"全选已载入","pickLoaded",false);
                button(30+bw,y,bw,"融合预览 · "+fusion.size(),"reviewMix",true);
                y+=52;

            }else{
            button(20, y, bw, "播放全部", "extPlayAll", true);
            if(rp.id>0)button(30+bw,y,bw,bookmarks.find(rp)==null?"收藏歌单":"取消收藏","bookmark",false);
            else button(30+bw,y,bw,"保存今日快照","saveRemote",false);
            y+=52;
            if(rp.id>0){
                float unit=(w-40)/3;
                String[] labels={"刷新","存为快照","下载歌单"};
                String[] actions={"refreshTracks","saveRemote","extDownload"};
                for(int i=0;i<(rp.platform==OnlineTrack.Platform.QQ?2:3);i++){
                    center(labels[i],20+unit*(i+.5f),y+19,13,true,accent(),unit-6);
                    hit(20+unit*i,y,unit,40,actions[i],labels[i]);
                }
                y+=44;
            }
            }
            folderBar(y,fusion.selecting);y+=52;
            upper = y; lower = h - foot - 10;
            sheetMax = Math.max(0, y + rp.tracks.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
            float base = y - Math.min(sheetMax, sheetScroll);
            if (extTracksLoading&&rp.tracks.isEmpty()) center("正在同步歌单曲目…", w / 2, base + 48, 13.5f, false, Theme.TEXT_SECONDARY, w - 44);
            else if (rp.tracks.isEmpty()) center("歌单暂无可读取曲目", w / 2, base + 48, 13.5f, false, Theme.TEXT_SECONDARY, w - 44);
            else for (int i = Math.max(0,(int)((upper-base)/66)); i < rp.tracks.size()&&base+66*i<lower; i++) onlineRow(rp.tracks.get(i), "extTrack:" + i, base + 66 * i, i < rp.tracks.size() - 1);
            g.restore(); upper = 0; lower = h;
        } else if (custom || queue) {
            left(custom ? "勾选显示在首页的推荐卡片（至少 1 张）" : items.size() + " 首可播放歌曲", 24, y - 4, 12, false, Theme.TEXT_SECONDARY, w - 48);
            y += 16; upper = y; lower = h - foot - 10; sheetMax = Math.max(0, y + items.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0); y -= Math.min(sheetMax, sheetScroll);
            int start = Math.max(0, (int) ((upper - y) / 66));
            for (int i = start; i < items.size() && y + 66 * i < lower; i++) {
                queueRow=i;row(items.get(i), y + 66 * i, custom ? "choose" : "queued", custom, i < items.size() - 1);
            }
            g.restore(); upper = 0; lower = h;
        } else if (playlistView && activePl != null) {
            button(20, y, w - 40, "播放全部  ·  " + items.size() + " 首", "playPlaylist", true);
            y += 54;
            float unit = (w - 40) / 3f;
            String[] labels = {"重命名", "整合同步", "删除歌单"};
            String[] actions = {"renamePlaylist", "syncLocal", "deletePlaylist"};
            for (int i = 0; i < 3; i++) {
                center(labels[i], 20 + unit * (i + .5f), y + 19, 13, true, i == 2 ? Theme.DANGER : accent(), unit - 6);
                hit(20 + unit * i, y, unit, 40, actions[i], labels[i]);
            }
            y += 46;
            upper = y; lower = h - foot - 10; sheetMax = Math.max(0, y + items.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0); y -= Math.min(sheetMax, sheetScroll);
            for (int i = Math.max(0,(int)((upper-y)/66)); i < items.size() && y+66*i<lower; i++) row(items.get(i), y + 66 * i, "plRow", false, i < items.size() - 1);
            if (items.isEmpty()) center("歌单为空，去搜索页添加歌曲", w / 2, y + 38, 13, false, Theme.TEXT_TERTIARY, w - 44);
            g.restore(); upper = 0; lower = h;
        } else {
            // 统一「＋」添加中心：2×2 Bento 网格 + 2-up CSV + 2 行 Inset Grouped 入口
            float gap = 10f, tw = (w - 40 - gap) / 2f;
            bentoTile(20, y, tw, 88, MUSIC, "本地音频", "多选导入设备文件", 0x20ffffff, "audio", true);
            bentoTile(20 + tw + gap, y, tw, 88, PLUS, "歌单下载", "链接 / 自动转码", 0x22ffffff, "playlist", false);
            y += 98;
            bentoTile(20, y, tw, 88, LIB, "导入歌词", "关联当前歌曲 · LRC", 0x22ffffff, "importLyrics", false);
            bentoTile(20 + tw + gap, y, tw, 88, STAR, "新建歌单", "创建自建合集", 0x22ffffff, "newPlaylist", false);
            y += 98;
            quickTile(20, y, tw, 58, LIST, "网易云 CSV", 0xffd08898, "netease");
            quickTile(20 + tw + gap, y, tw, 58, LIST, "QQ 音乐 CSV", 0xff7cc8a8, "qq");
            y += 70;
            glass(20, y, w - 40, 100, 18, Theme.SURFACE_CARD, 0x10141418, false);
            settingsRow(20, y, w - 40, "双平台账号与登录", neteaseBound || qqBound ? "已绑定" : "未绑定", "accounts", true, true);
            int dqActive = downloadQueue.activeCount();
            int dqFail = downloadQueue.failedCount();
            String qStat = dqActive > 0 ? dqActive + " 进行中" : (dqFail > 0 ? dqFail + " 项失败" : downloadQueue.items.size() + " 项记录");
            settingsRow(20, y + 50, w - 40, "下载任务队列", qStat, "downloads", false, true);
        }
        g.restore();
    }

    private void drawArtistBody(float y, float foot) {
        ArtistInfo ai = activeArtist;
        upper = y - 8;
        lower = h - foot - 10;
        if (ai == null) {
            center("请选择一位歌手查看详情", w / 2, y + 68, 14f, false, Theme.TEXT_SECONDARY, w - 48);
            upper = 0; lower = h;
            return;
        }
        String[] bioPair = ai.resolveBio(artistBioPriority);
        String bio = bioPair[0], bioSrc = bioPair[1];
        float bioCardH = bio.isEmpty() ? 58f : (artistBioExpanded ? 156f : 92f);
        float headH = 74f + bioCardH + 14f + 54f + 52f;
        float listH = ai.tracks.size() * 66f + 24f;
        sheetMax = Math.max(0, y + headH + listH - lower);
        g.save(); g.clip(0, upper, w, Math.max(1, lower - upper), 0);
        float cy = y - Math.min(sheetMax, sheetScroll);

        // 顶部歌手头卡：圆形头像 + 跨平台来源徽章 + 合并计数
        boolean isN = (ai.origins & Library.NETEASE) != 0;
        glass(20, cy, w - 40, 66, 20, isN ? 0x265a2430 : 0x221c4a3a, 0x0c141418, false);
        g.remoteArt(ai.avatarUrl, 29, cy + 9, 48, 48, 24, isN ? 0xff6e2838 : 0xff1c5240, 0xff141418, USER);
        left(ai.name.isEmpty() ? "歌手" : ai.name, 90, cy + 23, 16f, true, Theme.TEXT_PRIMARY, w - 122);
        left(ai.sourceLabel() + "  ·  " + ai.summaryLine(), 90, cy + 45, 11.5f, false, Theme.TEXT_SECONDARY, w - 122);
        cy += 76;

        // 歌手介绍卡：单平台有则用该平台；双平台均有则按设置优先级并注明来源
        glass(20, cy, w - 40, bioCardH, 18, Theme.SURFACE_CARD, 0x0c141418, false);
        String bioHead = bioSrc.isEmpty() ? "歌手介绍" : "歌手介绍  ·  来源：" + bioSrc;
        left(bioHead, 34, cy + 19, 11.5f, true, Theme.TEXT_TERTIARY, w - 148);
        if (!bio.isEmpty() || !ai.neteaseBio.isEmpty() || !ai.qqBio.isEmpty()) {
            right(artistBioPriority == ArtistInfo.BIO_QQ_FIRST ? "QQ 优先" : "网易云优先", w - 34, cy + 19, 11.2f, true, accent(), 82);
            hit(w - 118, cy + 4, 92, 28, "cycleBioPriority", "切换歌手介绍优先级");
        }
        if (bio.isEmpty()) {
            left(artistLoading ? "正在同步双平台歌手介绍与歌曲…" : "暂未获取到平台歌手介绍", 34, cy + 41, 12.2f, false, Theme.TEXT_SECONDARY, w - 68);
        } else {
            int lineMax = artistBioExpanded ? 4 : 2;
            String remaining = bio.replace('\n', ' ').replace('\r', ' ').trim();
            float ty = cy + 41;
            int stepLen = Math.max(18, Math.round((w - 68) / 12.6f));
            for (int l = 0; l < lineMax && !remaining.isEmpty(); l++) {
                boolean last = l == lineMax - 1 && remaining.length() > stepLen;
                String seg = last ? remaining.substring(0, Math.min(remaining.length(), stepLen - 1)) + "…"
                    : remaining.substring(0, Math.min(remaining.length(), stepLen));
                left(seg, 34, ty, 12.2f, false, Theme.TEXT_SECONDARY, w - 68);
                ty += 22f;
                remaining = remaining.length() > stepLen ? remaining.substring(stepLen).trim() : "";
            }
            hit(20, cy + 32, w - 40, bioCardH - 32, "toggleArtistBio", artistBioExpanded ? "收起介绍" : "展开介绍");
        }
        cy += bioCardH + 14;

        button(20, cy, w - 40, ai.tracks.isEmpty() ? (artistLoading ? "正在聚合双平台曲目…" : "暂无可展示曲目") : "播放全部  ·  " + ai.tracks.size() + " 首", "artistPlayAll", !ai.tracks.isEmpty());
        cy += 54;
        folderBar(cy, false);
        cy += 52;
        if (ai.tracks.isEmpty() && !artistLoading) {
            center("暂未获取到该歌手曲目", w / 2, cy + 44, 13.5f, false, Theme.TEXT_SECONDARY, w - 48);
        } else {
            for (int i = 0; i < ai.tracks.size(); i++) {
                onlineRow(ai.tracks.get(i), "artistTrack:" + i, cy + i * 66f, i < ai.tracks.size() - 1);
            }
        }
        g.restore(); upper = 0; lower = h;
    }

    private void drawSettingsBody(float y, float foot) {
        upper = y; lower = h - foot - 10;
        float contentH = 1138f;
        sheetMax = Math.max(0, y + contentH - lower);
        g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
        float cy = y - Math.min(sheetMax, sheetScroll);
        int acc = accent();

        // 1. 外观与动效（克制 Apple 玻璃分段胶囊，去掉突兀大块纯蓝）
        left("外观与动效", 26, cy + 10, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 24;
        glass(20, cy, w - 40, 42, 21, 0x16ffffff, 0x0cffffff, false);
        float sw = (w - 46) / 3f;
        for (int i = 0; i < 3; i++) {
            boolean chosen = accentMode == i;
            float sx = 23 + i * sw;
            if (chosen) {
                liquidCapsule(sx, cy + 3, sw, 36, 18);
                g.fill(sx + 10, cy + 18, 6, 6, 3, acc);
            }
            center(Theme.ACCENT_LABELS[i], sx + sw / 2 + (chosen ? 3 : 0), cy + 21, 12.5f, chosen, chosen ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, sw - 16);
            hit(sx, cy, sw, 42, "accent:" + i, Theme.ACCENT_LABELS[i]);
        }
        cy += 54;
        glass(20, cy, w - 40, 150, 18, Theme.SURFACE_CARD, 0x0c141418, false);
        settingsRow(20, cy, w - 40, "动效与玻璃", motionLabel(), "motion", true, true);
        toggleRow(20, cy + 50, w - 40, "减少动态效果", sound.reduceMotion, "audioMotion", true);
        toggleRow(20, cy + 100, w - 40, "齿轮触觉反馈", hapticsEnabled, "toggleHaptics", false);
        cy += 168;

        // 2. 账号与平台优先级（集中管理双平台登录、歌单同步、歌手介绍与音源顺序）
        left("账号与平台优先级", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 250, 18, Theme.SURFACE_CARD, 0x10141418, false);
        settingsRow(20, cy, w - 40, "网易云音乐", neteaseBadge, "accounts", true, true);
        settingsRow(20, cy + 50, w - 40, "QQ 音乐", qqBadge, "accounts", true, true);
        toggleRow(20, cy + 100, w - 40, "自动同步外部歌单", autoSyncPlaylists, "toggleAutoSync", true);
        settingsRow(20, cy + 150, w - 40, "歌手介绍优先级", artistBioPriority == ArtistInfo.BIO_QQ_FIRST ? "QQ 音乐优先" : "网易云优先", "cycleBioPriority", true, true);
        settingsRow(20, cy + 200, w - 40, "全局音源顺序", sourceOrderLabel(globalSourceOrder), "cycleSourceOrder", false, true);
        cy += 268;

        // 3. 播放与音频（含 0.12.0 DSP 与 AutoEq）
        left("播放与音频", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 150, 18, Theme.SURFACE_CARD, 0x10141418, false);
        String[] tierNames = {"", "HD", "无损", "Hi-Res"};
        settingsRow(20, cy, w - 40, "音质偏好", tierNames[Math.max(1, Math.min(3, lib.prefer))], "quality", true, true);
        settingsRow(20, cy + 50, w - 40, "播放与歌词", directPlay ? "点歌即播" : "点歌时询问", "playOptions", true, true);
        settingsRow(20, cy + 100, w - 40, "听感与输出", sound.bypass ? "已旁路" : (sound.autoEqName.isEmpty() ? "均衡器 · 交叉馈送" : sound.autoEqName), "sound", false, true);
        cy += 168;

        // 4. 下载与统一曲库（0.9.9 撤销误合并 + G1 下载队列）
        left("下载与统一曲库", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 200, 18, Theme.SURFACE_CARD, 0x10141418, false);
        int qAct = downloadQueue.activeCount(), qFail = downloadQueue.failedCount();
        settingsRow(20, cy, w - 40, "下载任务队列", qAct > 0 ? qAct + " 进行中" : (qFail > 0 ? qFail + " 失败" : downloadQueue.items.size() + " 项"), "downloads", true, true);
        settingsRow(20, cy + 50, w - 40, "默认音质 / 格式", defaultQualityLabel + " · " + defaultFormatLabel, "playlist", true, true);
        settingsRow(20, cy + 100, w - 40, "撤销最近合并", lib.mergeHistory.isEmpty() ? "无记录" : lib.mergeHistory.size() + " 条可撤销", "undoMerge", true, true);
        settingsRow(20, cy + 150, w - 40, "清理临时缓存 (流/封面)", cacheSizeText, "clearCache", false, true);
        cy += 218;

        // 5. 备份与关于（不再重复放置我的专辑 / 听歌日历）
        left("备份与关于", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 250, 18, Theme.SURFACE_CARD, 0x0c141418, false);
        settingsRow(20, cy, w - 40, "导出备份 (JSON)", "含专辑与时长", "backupExport", true, true);
        settingsRow(20, cy + 50, w - 40, "导入 / 恢复备份", "兼容 v1/v2", "backupImport", true, true);
        settingsRow(20, cy + 100, w - 40, "清空播放历史", lib.history.size() + " 条", "clearHistory", true, true);
        settingsRow(20, cy + 150, w - 40, "在 GitHub 查看更新", versionLabel, "updates", true, true);
        settingsRow(20, cy + 200, w - 40, "检查本地安装包", "签名与版本", "verifyApp", false, true);
        cy += 268;
        center("ShangyinMusic  "+versionLabel+"  ·  离线曲目 " + offlineCacheText + "  ·  " + backupStatusText, w / 2, cy + 10, 11.2f, false, Theme.TEXT_TERTIARY, w - 40);
        g.restore(); upper = 0; lower = h;
    }

    private void drawDownloadsBody(float y, float foot) {
        List<DownloadQueue.Task> list = downloadQueue.snapshot();
        int queued = 0, running = 0, paused = 0, done = 0, fail = 0, cancelled = 0;
        for (DownloadQueue.Task t : list) {
            switch (t.state) {
                case DownloadQueue.RUNNING: running++; break;
                case DownloadQueue.PAUSED: paused++; break;
                case DownloadQueue.DONE: done++; break;
                case DownloadQueue.FAILED: fail++; break;
                case DownloadQueue.CANCELLED: cancelled++; break;
                default: queued++; break;
            }
        }
        String summary = formatDownloadSummary(w < 380f, queued, running, paused, done, fail, cancelled);
        int summaryColor = (fail > 0 || cancelled > 0) ? Theme.DANGER : Theme.TEXT_SECONDARY;
        left(summary, 24, y - 6, 11.8f, false, summaryColor, w - 48);
        y += 14;
        float gap = 8f, bw = (w - 40 - gap * 2) / 3f;
        quickTile(20, y, bw, 56, !downloadRunning || downloadPaused ? PLAY : PAUSE,
            !downloadRunning ? "继续一批" : downloadPaused ? "继续队列" : "暂停队列", Theme.TEXT_PRIMARY, "pauseDownload");
        quickTile(20 + bw + gap, y, bw, 56, REPEAT, "重试一批",
            (fail + cancelled) > 0 ? accent() : Theme.TEXT_TERTIARY, "dlRetryAll");
        quickTile(20 + (bw + gap) * 2, y, bw, 56, X, "清已完成",
            done > 0 ? Theme.TEXT_SECONDARY : Theme.TEXT_TERTIARY, "dlClearDone");
        y += 70;

        float totalH = 0f;
        for (int i = 0; i < list.size(); i++) totalH += downloadRowHeight(list.get(i));
        upper = y; lower = h - foot - 10;
        sheetMax = Math.max(0, y + totalH - lower);
        float scrollOffset = Math.max(0f, Math.min(sheetMax, sheetScroll));
        g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
        float base = y - scrollOffset;
        if (list.isEmpty()) {
            center("暂无下载任务", w / 2, base + 48, 15, true, Theme.TEXT_SECONDARY, w - 44);
            center("前往「资料库 → ＋ → 歌单下载」添加任务", w / 2, base + 78, 12, false, Theme.TEXT_TERTIARY, w - 44);
        } else {
            int acc = accent();
            float actionW = 66f;
            float actionX = w - 20f - actionW;
            float textMaxW = Math.max(80f, actionX - 24f - 10f);
            float ty = base;
            for (int i = 0; i < list.size(); i++) {
                DownloadQueue.Task t = list.get(i);
                float rh = downloadRowHeight(t);
                if (ty >= lower) break;
                if (ty + rh > upper) {
                    boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
                    boolean hasErrMsg = isErr && t.message != null && !t.message.trim().isEmpty();
                    boolean isDone = t.state == DownloadQueue.DONE;
                    String title = (t.title == null || t.title.isEmpty()) ? "未知歌曲" : t.title;
                    left(title, 24, ty + 20, 14f, true, Theme.TEXT_PRIMARY, textMaxW);

                    String statusLine = (t.artist == null || t.artist.isEmpty() ? "" : t.artist + "  ·  ")
                        + downloadStateText(t)
                        + (!isErr && t.message != null && !t.message.isEmpty() ? "  ·  " + t.message : "");
                    int mc = isErr ? Theme.DANGER : isDone ? Theme.SUCCESS : Theme.TEXT_SECONDARY;
                    left(statusLine, 24, ty + 39, 11.4f, false, mc, textMaxW);

                    if (hasErrMsg) {
                        left("原因：" + t.message.trim(), 24, ty + 56, 11.2f, false, Theme.DANGER, textMaxW);
                    }

                    // 进度不明时不显示误导性空满格条；完成满格，已知进度显示实际比例
                    float barY = hasErrMsg ? ty + 68f : ty + 53f;
                    if (isDone || t.progress > 0) {
                        float prog = isDone ? 1f : Math.min(1f, t.progress / 100f);
                        g.fill(24, barY, textMaxW, 2.5f, 1.25f, 0x1cffffff);
                        g.fill(24, barY, textMaxW * prog, 2.5f, 1.25f, isDone ? Theme.SUCCESS : acc);
                    }

                    String actionLabel = downloadActionLabel(t.state);
                    float btnY = ty + (rh - 38f) * 0.5f;
                    int btnFill = isErr ? Spring.withAlpha(acc, .16f) : 0x12ffffff;
                    int btnText = isErr ? acc : Theme.TEXT_SECONDARY;
                    g.fill(actionX, btnY, actionW, 38f, 12f, btnFill);
                    center(actionLabel, actionX + actionW * 0.5f, btnY + 19f,
                        actionLabel.length() > 2 ? 11.2f : 12.2f, true, btnText, actionW - 8f);
                    hit(actionX, btnY, actionW, 38f, "dlTask:" + t.id, actionLabel);
                    if (i < list.size() - 1) hairline(24, ty + rh - 0.6f, w - 48);
                }
                ty += rh;
            }
        }
        g.restore(); upper = 0; lower = h;
    }

    private static float downloadRowHeight(DownloadQueue.Task t) {
        boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
        boolean hasReason = isErr && t.message != null && !t.message.trim().isEmpty();
        return hasReason ? 82f : 68f;
    }

    private static String downloadStateText(DownloadQueue.Task t) {
        switch (t.state) {
            case DownloadQueue.RUNNING: return t.progress > 0 ? "进行中 " + t.progress + "%" : "下载中";
            case DownloadQueue.PAUSED: return t.progress > 0 ? "已暂停 " + t.progress + "%" : "已暂停";
            case DownloadQueue.DONE: return "已完成";
            case DownloadQueue.FAILED: return "失败";
            case DownloadQueue.CANCELLED: return "已取消";
            default: return "排队中";
        }
    }

    private static String downloadActionLabel(int state) {
        if (state == DownloadQueue.FAILED || state == DownloadQueue.CANCELLED) return "重试";
        if (state == DownloadQueue.PAUSED) return "继续";
        if (state == DownloadQueue.DONE) return "移除记录";
        return "暂停";
    }

    private static String formatDownloadSummary(boolean narrow, int queued, int running, int paused, int done, int fail, int cancelled) {
        StringBuilder sb = new StringBuilder();
        // 窄屏优先保留异常和待处理分组，省略数量为 0 的分组
        if (narrow) {
            appendCount(sb, "失败", fail);
            appendCount(sb, "取消", cancelled);
            appendCount(sb, "进行", running);
            appendCount(sb, "排队", queued);
            appendCount(sb, "暂停", paused);
            if (sb.length() == 0 || done > 0 && sb.length() < 18) appendCount(sb, "完成", done);
        } else {
            appendCount(sb, "进行", running);
            appendCount(sb, "排队", queued);
            appendCount(sb, "暂停", paused);
            appendCount(sb, "失败", fail);
            appendCount(sb, "取消", cancelled);
            appendCount(sb, "完成", done);
        }
        return sb.length() == 0 ? "当前无待处理任务" : sb.toString();
    }

    private static void appendCount(StringBuilder sb, String label, int n) {
        if (n <= 0) return;
        if (sb.length() > 0) sb.append("  ·  ");
        sb.append(label).append(' ').append(n);
    }

    private static String sourceOrderLabel(int order) {
        switch (order) {
            case 1: return "网易云优先";
            case 2: return "QQ 优先";
            case 3: return "仅本地";
            default: return "自动切换";
        }
    }
}
