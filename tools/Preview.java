package studio.flow;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.util.ArrayDeque;
import java.util.HashMap;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Headless design proof for ShangyinMusic. Uses Studio directly. */
public final class Preview extends Brush {
    Graphics2D g;
    static BufferedImage covers;
    ArrayDeque<Graphics2D> stack = new ArrayDeque<>();
    HashMap<String, Path2D.Float> paths = new HashMap<>();
    static String fontName = System.getProperty("flow.font", "Noto Sans CJK SC");

    Preview(Graphics2D graph) {
        g = graph;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    // Illustration of the dock for the desktop proof. Android evaluates the shader on the GPU.
    BufferedImage surface;
    private int stripWidth,stripY;
    @Override boolean beginDock(float w,float h,float mini){
        stripWidth=Math.round(w);stripY=Math.round(mini)-12;
        return dockBlur>0&&surface!=null&&stripY>0;
    }
    @Override void endDock(){
        int w=stripWidth,y=stripY;
        int scale=surface.getWidth()/w;
        BufferedImage down=new BufferedImage(w/5,32,BufferedImage.TYPE_INT_RGB);
        Graphics2D d=down.createGraphics();
        d.setRenderingHints(g.getRenderingHints());
        d.drawImage(surface,0,0,w/5,32,0,y*scale,w*scale,(y+160)*scale,null);
        d.dispose();
        BufferedImage blur=new BufferedImage(w,160,BufferedImage.TYPE_INT_RGB);
        d=blur.createGraphics();d.setRenderingHints(g.getRenderingHints());
        d.drawImage(down,0,0,w,160,null);d.dispose();
        BufferedImage layer=new BufferedImage(w,160,BufferedImage.TYPE_INT_ARGB);
        for(int j=12;j<145;j++){
            if(j>=72&&j<83)continue;
            float r=j<77?26:31,vy=j-(j<77?Math.max(38,Math.min(j,46)):114);
            for(int i=14;i<w-14;i++){
                float vx=i-Math.max(14+r,Math.min(i,w-14-r));
                float dist=(float)Math.sqrt(vx*vx+vy*vy);
                if(dist>r)continue;
                float a=Spring.clamp((dist/r-.32f)/.68f,0,1);
                float t=a*a*(3-2*a)*8/Math.max(.001f,dist);
                layer.setRGB(i,j,blur.getRGB(Math.round(i-vx*t),Math.round(j-vy*t)));
            }
        }
        g.drawImage(layer,0,y,null);
    }
    private Graphics2D parent;
    private BufferedImage background;
    private int bw,bh;
    @Override boolean beginBackdrop(float w,float h){
        parent=g;bw=(int)w;bh=(int)h;
        int cols=Math.max(1,bw/5),rows=Math.max(1,bh/5);
        background=new BufferedImage(cols,rows,BufferedImage.TYPE_INT_RGB);
        g=background.createGraphics();g.setRenderingHints(parent.getRenderingHints());
        g.scale(cols/(double)bw,rows/(double)bh);return true;
    }
    @Override void endBackdrop(){
        g.dispose();g=parent;parent=null;
        float[] weights={1f/16,4f/16,6f/16,4f/16,1f/16};
        java.awt.image.ConvolveOp horizontal=new java.awt.image.ConvolveOp(new java.awt.image.Kernel(5,1,weights),java.awt.image.ConvolveOp.EDGE_NO_OP,null);
        java.awt.image.ConvolveOp vertical=new java.awt.image.ConvolveOp(new java.awt.image.Kernel(1,5,weights),java.awt.image.ConvolveOp.EDGE_NO_OP,null);
        for(int i=0;i<3;i++)background=vertical.filter(horizontal.filter(background,null),null);
        g.drawImage(background,0,0,bw,bh,null);background=null;
    }
    void save() { stack.push(g); g = (Graphics2D) g.create(); }
    void saveAlpha(float x, float y, float w, float h, float alpha) {
        stack.push(g); g = (Graphics2D) g.create();
        float a = Math.max(0f, Math.min(1f, alpha));
        if (a < 0.996f) {
            float base = 1f;
            if (g.getComposite() instanceof AlphaComposite) base = ((AlphaComposite) g.getComposite()).getAlpha();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, base * a))));
        }
    }
    void restore() { g.dispose(); g = stack.pop(); }
    void translate(float dx, float dy) { g.translate(dx, dy); }
    void scale(float sx, float sy, float cx, float cy) { g.translate(cx, cy); g.scale(sx, sy); g.translate(-cx, -cy); }
    void rotate(float d, float x, float y) { g.rotate(Math.toRadians(d), x, y); }
    Shape box(float x, float y, float w, float h, float r) { return new RoundRectangle2D.Float(x, y, w, h, r * 2, r * 2); }
    private final Path2D.Float panelPath=new Path2D.Float();
    private final Pen panelPen = new Pen() {
        public void move(float x,float y){panelPath.moveTo(x,y);}
        public void line(float x,float y){panelPath.lineTo(x,y);}
        public void cubic(float a,float b,float c,float d,float e,float f){panelPath.curveTo(a,b,c,d,e,f);}
        public void close(){panelPath.closePath();}
    };
    @Override void clipPlayer(float l,float t,float r,float b,float inset,float crown,float heel){
        panelPath.reset();
        playerContour(panelPen,l,t,r,b,inset,crown,heel);
        g.clip(panelPath);
    }
    void clip(float x, float y, float w, float h, float r) { g.clip(box(x, y, w, h, r)); }
    void glow(float x, float y, float r, int c) {
        g.setPaint(new RadialGradientPaint(x, y, r, new float[]{0, 1}, new Color[]{new Color(c, true), new Color(c & 0xffffff, true)}));
        g.fill(new Ellipse2D.Float(x - r, y - r, r * 2, r * 2));
    }
    void fill(float x, float y, float w, float h, float r, int c) { g.setColor(new Color(c, true)); g.fill(box(x, y, w, h, r)); }
    void edge(float x, float y, float w, float h, float r, float t, int c) {
        g.setColor(new Color(c, true)); g.setStroke(new BasicStroke(t)); g.draw(box(x, y, w, h, r));
    }
    void edgeDiag(float x, float y, float w, float h, float r, float t, int a, int b) {
        if (w <= 0 || h <= 0) return;
        g.setPaint(new GradientPaint(x, y, new Color(a, true), x + w, y + h, new Color(b, true)));
        g.setStroke(new BasicStroke(t)); g.draw(box(x, y, w, h, r));
    }
    void gradient(float x, float y, float w, float h, float r, int a, int b) {
        g.setPaint(new GradientPaint(x, y, new Color(a, true), x, y + h, new Color(b, true))); g.fill(box(x, y, w, h, r));
    }
    void gradientDiag(float x, float y, float w, float h, float r, int a, int b) {
        if (w <= 0 || h <= 0) return;
        g.setPaint(new GradientPaint(x, y, new Color(a, true), x + w, y + h, new Color(b, true))); g.fill(box(x, y, w, h, r));
    }
    void art(int i, float x, float y, float w, float h, float r) {
        if (i < 0) { gradient(x, y, w, h, r, 0xff2c3342, 0xff16171d); path(Icons.MUSIC, x + w * .31f, y + h * .31f, w * .38f, 1.8f, 0xd8ffffff); return; }
        save(); clip(x, y, w, h, r);
        double k = covers.getWidth() * .5, scale = Math.max(w, h) / (k - 6);
        g.translate(x + w / 2, y + h / 2); g.scale(scale, scale); g.translate(-k * (i % 2 + .5), -k * (i / 2 + .5));
        g.drawImage(covers, 0, 0, null); restore();
    }
    void responsePath(float x,float step,float[] y,float baseline,int stroke,int fill){
        Path2D.Float shape=new Path2D.Float();
        shape.moveTo(x,y[0]);
        for(int i=1;i<y.length;i++)shape.lineTo(x+i*step,y[i]);
        save();
        g.setStroke(new BasicStroke(2.2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(new Color(stroke,true));
        g.draw(shape);
        shape.lineTo(x+(y.length-1)*step,baseline);
        shape.lineTo(x,baseline);
        shape.closePath();
        g.setColor(new Color(fill,true));
        g.fill(shape);
        restore();
    }
    void path(String d, float x, float y, float size, float t, int c) {
        Path2D.Float p = paths.get(d);
        if (p == null) {
            final Path2D.Float shape = new Path2D.Float();
            Brush.trace(d, new Pen() {
                public void move(float x, float y) { shape.moveTo(x, y); }
                public void line(float x, float y) { shape.lineTo(x, y); }
                public void cubic(float a, float b, float c, float d, float e, float f) { shape.curveTo(a, b, c, d, e, f); }
                public void close() { shape.closePath(); }
            });
            paths.put(d, shape); p = shape;
        }
        save(); g.translate(x, y); g.scale(size / 24, size / 24); g.setColor(new Color(c, true));
        if (t == 0) g.fill(p);
        else { g.setStroke(new BasicStroke(t * 24 / size, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(p); }
        restore();
    }
    float measure(String s,float size,boolean bold){
        return g.getFontMetrics(new Font(fontName,bold?Font.BOLD:Font.PLAIN,12).deriveFont(size)).stringWidth(s);
    }
    void text(String s, float x, float y, float size, boolean bold, int c, int align, float width) {
        Font font = new Font(fontName, bold ? Font.BOLD : Font.PLAIN, 12).deriveFont(size);
        g.setFont(font); g.setColor(new Color(c, true));
        FontMetrics m = g.getFontMetrics();
        if (m.stringWidth(s) > width) {
            while (s.length() > 0 && m.stringWidth(s + "…") > width) s = s.substring(0, s.length() - 1);
            s += "…";
        }
        g.drawString(s, x - m.stringWidth(s) * align / 2f, y + (m.getAscent() - m.getDescent()) / 2f);
    }
    static BufferedImage screen(Studio ui, int width, int h, int scale) {
        BufferedImage img = new BufferedImage(width * scale, h * scale, BufferedImage.TYPE_INT_RGB);
        Preview brush = new Preview(img.createGraphics());
        brush.surface=img;brush.g.scale(scale, scale);
        ui.draw(brush, width, h, 26, 14);
        brush.g.dispose(); return img;
    }

    static void sampleLibrary(Studio ui){
        for(int i=0;i<35;i++){
            ui.listening.days.put(java.time.LocalDate.now().minusDays(i).toEpochDay(),(long)((5+i*i*11+i*9)%135)*60000L);
        }
        ui.listening.revision++;
        ui.sleeves.clear();
        for(int i=0;i<4;i++){
            ui.lib.songs.get(i).album=ui.lib.songs.get(i).name;ui.sleeves.add(i);ui.albums.add(CollectionView.key(ui.lib.songs.get(i)));
        }
    }
    public static void main(String[] args) throws Exception {
        covers = ImageIO.read(new File("app/src/main/assets/covers.png"));
        Library lib = new Library();
        Studio ui = new Studio(lib); ui.length = 32000;
        int sc = args.length > 0 ? Integer.parseInt(args[0]) : 2;
        File out = new File("docs/ui"); out.mkdirs();

        String[] views = {"home", "playing", "lyrics", "lyrics-guide", "lyrics-zen", "cards", "library", "device", "search",
            "quality", "next", "playlists", "online-action", "import", "settings", "downloads", "sound", "landscape", "calendar", "playOptions", "records", "sleeve"};
        for (String key : views) {
            ui.sheet = ""; ui.renderSheet = ""; ui.sheetOpen = -1f; ui.player = false;
            ui.tab = 0; ui.filter = 0; ui.lyricsOpen = false; ui.lyricMix = -1f; ui.lyricFocus = 0f; ui.index = 0;
            ui.stage.jump();
            ui.neteaseBound = false; ui.qqBound = false; ui.accountActive = false;
            ui.neteaseCreated.clear(); ui.neteaseSubscribed.clear(); ui.qqPlaylists.clear(); ui.qqSubscribed.clear(); ui.playlistPlatform=0; ui.foldedPlaylists=0;
            ui.onlineResults.clear(); ui.query = ""; ui.downloadQueue = new DownloadQueue();
            lib.playlists.clear();

            if(key.equals("home")){
                lib.remember(3);lib.remember(2);lib.remember(1);
                ui.position=9600;
            }
            if (!key.equals("home")) { ui.playing = true; ui.position = 11000; lib.now().liked = true; }
            if(ui.collection.handles(key)){
                ui.sheet=key;ui.tab=2;
                sampleLibrary(ui);if(key.equals("records"))ui.collection.rack.snap(1);
            }
            if(key.equals("sleeve")){
                ui.tab=2;ui.sheet="records";
                ui.collection.openSleeve(ui,1);ui.collection.drawer.snap(1);
            }
            if (key.equals("playing")) ui.player = true;
            if (key.equals("lyrics") || key.equals("lyrics-guide") || key.equals("lyrics-zen")) {
                ui.player = true; ui.lyricsOpen = true; ui.lyricMix = 1f;
                ui.guide = true; ui.lyricsSheet = Lyrics.guide(0); ui.position = 13900;
                if (key.equals("lyrics-zen")) ui.lyricFocus = 1f;
            }
            if(key.equals("landscape")){ui.player=true;ui.lyricsOpen=true;ui.lyricsSheet=Lyrics.guide(0);ui.guide=true;}
            if(key.equals("sound")){ui.player=true;ui.sheet="sound";ui.sound.choose(1);ui.output="机身扬声器";ui.effects="均衡器已启用";}
            if (key.equals("cards")) ui.sheet = "custom";
            if (key.equals("library")) ui.tab = 2;
            if (key.equals("device")) ui.tab = 3;
            if (key.equals("search")) ui.tab = 1;
            if (key.equals("quality")) { ui.player = true; ui.sheet = "quality"; }
            if (key.equals("next")) ui.index = 1;
            if (key.equals("import")) {
                ui.tab = 2; ui.sheet = "import"; ui.neteaseBound = true; ui.accountActive = true;
                ui.downloadQueue.upsertTrack(1L, "示例曲", "歌手", "", DownloadOptions.Quality.EXHIGH, DownloadOptions.Format.MP3, true);
            }
            if (key.equals("settings")) {
                ui.sheet = "settings"; ui.neteaseBound = true; ui.accountActive = true;
                ui.neteaseBadge = "已绑定 · 示例账号"; ui.cacheSizeText = "12.4 MB"; ui.offlineCacheText = "8.6 MB";
            }
            if (key.equals("downloads")) {
                ui.sheet = "downloads";
                DownloadQueue.Task t1 = ui.downloadQueue.upsertTrack(1L, "海风来信", "Shangyin Studio", "", DownloadOptions.Quality.EXHIGH, DownloadOptions.Format.MP3, true);
                ui.downloadQueue.update(t1.id, DownloadQueue.RUNNING, 62, "转码 MP3");
                DownloadQueue.Task t2 = ui.downloadQueue.upsertTrack(2L, "红色时差", "Shangyin Studio", "", DownloadOptions.Quality.LOSSLESS, DownloadOptions.Format.FLAC, true);
                ui.downloadQueue.update(t2.id, DownloadQueue.DONE, 100, "FLAC");
                DownloadQueue.Task t3 = ui.downloadQueue.upsertTrack(3L, "烂泥", "草东没有派对", "", DownloadOptions.Quality.EXHIGH, DownloadOptions.Format.MP3, true);
                ui.downloadQueue.update(t3.id, DownloadQueue.FAILED, 0, "需要会员");
            }
            if (key.equals("playlists")) {
                ui.tab = 2; ui.filter = 2;
                ui.qqBound=true;
                ui.foldedPlaylists=2;
                ui.qqPlaylists.add(new RemotePlaylist(OnlineTrack.Platform.QQ,4,"我喜欢","我","",91,false));
                ui.qqSubscribed.add(new RemotePlaylist(OnlineTrack.Platform.QQ,5,"海岸公路","夏日来信","",36,true));
                lib.createPlaylist("通勤精选");
                ui.neteaseBound = true; ui.accountActive = true;
                ui.neteaseCreated.add(new RemotePlaylist(OnlineTrack.Platform.NETEASE, 1L, "我喜欢的音乐", "我", "", 128, false));
                ui.neteaseCreated.add(new RemotePlaylist(OnlineTrack.Platform.NETEASE, 2L, "深夜独立摇滚", "我", "", 46, false));
                ui.neteaseSubscribed.add(new RemotePlaylist(OnlineTrack.Platform.NETEASE, 3L, "云音乐热歌榜", "网易云音乐", "", 200, true));
            }
            if (key.equals("online-action")) {
                ui.tab = 1; ui.query = "草东";
                OnlineTrack demo = OnlineTrack.netease(409872504L, "烂泥", "草东没有派对", "丑奴儿", 149000, "", true);
                ui.onlineResults.add(demo);
                ui.onlineStatus = "网易云 15 首 · QQ 音乐 12 首";
                ui.pendingOnlineTrack = demo;
                ui.sheet = "onlineAction"; ui.renderSheet = "onlineAction"; ui.sheetOpen = 1f;
            }
            if (key.equals("lyrics-guide")) {
                // 先按静止态排版，再向下滚动模拟拖拽浏览歌词触发时间指示线与虚化目标进度条
                screen(ui, 412, 892, sc);
                ui.stage.move(ui.stage.offset(), -126f);
                ui.stage.step(0.016f, false);
            }
            BufferedImage img = key.equals("landscape")?screen(ui,892,456,sc):screen(ui, 412, 892, sc);
            ImageIO.write(img, "png", new File(out, key + ".png"));
        }
    }
}
