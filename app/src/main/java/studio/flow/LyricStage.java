package studio.flow;

import java.util.ArrayList;
import static studio.flow.Spring.*;

/** Measured lines, inertial browsing, magnetic scrub guide and track-following. */
final class LyricStage {
    private final Spring scroll = Spring.fromResponse(0, .52f, .91f, .08f);
    private final Spring focus = Spring.fromResponse(0, .39f, 1, .002f);
    private Lyrics.Sheet sheet;
    private float width, font, pitch, max, hold, velocity;
    float top, bottom;
    private boolean dragging, reset = true;
    private static final class Run {
        String text;
        int start;
        float width;
        float[] advances;
        float lit(float cursor){
            float offset=clamp(cursor-start,0,text.length());
            if(advances==null)return width*offset/Math.max(1,text.length());
            int i=(int)offset;
            return i>=text.length()?width:lerp(advances[i],advances[i+1],offset-i);
        }
        Run(String s, int offset, float w) { text = s; start = offset; width = w; }
    }
    private static final class Row {
        ArrayList<Run> primary, translation;
        float start, center, height;
    }
    private Row[] rows = {};

    boolean has(float y) { return rows.length > 0 && y >= top && y < bottom; }
    float offset() { return scroll.value; }
    boolean browsing() { return dragging || hold > 0; }
    boolean dragging() { return dragging; }

    /** 拖拽/浏览同步歌词时，返回中心指示线所指的目标歌词行时间戳；未浏览返回 -1。 */
    private int offsetMs,fontStep;
    private boolean translation;
    int targetTimeMs() {
        if (!browsing() || sheet == null || !sheet.synced || rows.length == 0) return -1;
        return Math.max(0,sheet.lines.get(targetIndex()).timeMs-offsetMs);
    }

    int targetIndex() {
        if (rows.length == 0) return 0;
        float wanted = scroll.value + rows[0].center;
        int low=0,high=rows.length-1;
        while(low<high){
            int mid=(low+high)>>>1;
            if(wanted>(rows[mid].center+rows[mid+1].center)*.5f)low=mid+1;
            else high=mid;
        }
        return low;
    }

    void follow() { hold = velocity = 0; dragging = false; }
    void jump() { follow(); reset = true; }
    void move(float start, float dy) { dragging = true; hold = 3.8f; velocity = 0; scroll.snap(clamp(start - dy, 0, max)); }
    void release(float vy) { dragging = false; velocity = clamp(-vy, -2300, 2300); }

    boolean step(float dt, boolean reduced) {
        if (!dragging && hold > 0) {
            hold = Math.max(0, hold - dt);
            if (!reduced && Math.abs(velocity) > 1) {
                scroll.snap(clamp(scroll.value + dt * velocity, 0, max));
                velocity *= Math.exp(-6 * dt);
            }
        }
        if (reduced) { scroll.snap(scroll.target); focus.snap(focus.target); }
        return scroll.step(dt) | focus.step(dt) | (hold > 0 && !dragging);
    }

    private ArrayList<Run> wrap(Brush g, String text, float size, boolean bold, boolean timed) {
        ArrayList<Run> list = new ArrayList<>();
        for (int off = 0; off < text.length(); ) {
            int end = off, space = -1;
            float[] widths=timed?new float[32]:null;
            float measured=0;
            while (end < text.length()) {
                int next = end + Character.charCount(text.codePointAt(end));
                float advance=g.measure(text.substring(off,next),size,bold);
                if(advance>width-4&&end>off)break;
                if(timed){
                    if(next-off>=widths.length)widths=java.util.Arrays.copyOf(widths,widths.length*2);
                    if(next-end==2)widths[next-off-1]=(measured+advance)/2;
                    widths[next-off]=advance;
                }
                measured=advance;
                end = next;
                if (Character.isWhitespace(text.charAt(end - 1))) space = end;
            }
            if (end < text.length() && space > off + (end - off) / 2 && Character.isLetter(text.charAt(end)) && text.charAt(end) < 128) end = space;
            String s = text.substring(off, end);
            Run run=new Run(s,off,timed?widths[end-off]:g.measure(s,size,bold));
            run.advances=widths;
            list.add(run);
            off = end;
        }
        return list;
    }

    private void layout(Studio u, float w) {
        sheet = u.lyricsSheet; width = w; reset = true; follow();
        fontStep=u.fontStep;translation=u.translation;
        font = clamp(w * .085f, 23, u.w > u.h ? 26 : 32)+(fontStep-1)*3;
        pitch = font * 1.32f;
        rows = new Row[sheet.lines.size()];
        float pos = 0;
        for (int i = 0; i < rows.length; i++) {
            Lyrics.Line line = sheet.lines.get(i);
            Row r = rows[i] = new Row();
            r.start = pos;
            r.primary = wrap(u.g, line.text, font, true,line.marks!=null);
            r.translation = wrap(u.g, translation?line.trans:"", 16, false,false);
            r.height = Math.max(pitch, r.primary.size() * pitch) + r.translation.size() * 23 + 24;
            r.center = pos + r.height / 2;
            pos += r.height;
        }
        max = rows.length == 0 ? 0 : rows[rows.length - 1].center - rows[0].center;
    }

    void draw(Studio u, float x, float y, float w, float height) {
        draw(u, x, y, w, height, false);
    }

    void draw(Studio u, float x, float y, float w, float height, boolean zen) {
        Brush g = u.g;
        top = y; bottom = y + height;
        offsetMs=u.lyricOffset;
        if (sheet != u.lyricsSheet || width != w || fontStep!=u.fontStep || translation!=u.translation) layout(u, w);
        if (rows.length == 0) {
            boolean remote=u.lib.now().hasOnline()&&u.lib.now().lyricUri.isEmpty();
            boolean retry=remote&&u.globalSourceOrder!=3;
            String empty=remote?(retry?"暂未获取到歌词":"离线暂无歌词"):"暂无歌词";
            float mid=x+w/2,base=y+height*.43f;
            u.center(u.lyricsLoading?"正在加载歌词…":empty,mid,base,23,true,0xeaffffff,w);
            if(!zen&&!u.lyricsLoading){
                float bw=retry?Math.min(128,(w-20)/2):Math.min(144,w-8);
                if(retry)u.button(mid-bw-5,base+28,bw,"重新加载","retryLyrics",true);
                u.button(retry?mid+5:mid-bw/2,base+28,bw,"导入本地歌词","importLyrics",false);
            }
            return;
        }
        int active = sheet.synced ? sheet.indexAt(u.position+offsetMs) : -1;
        int idx = Math.max(0, active);
        float target = rows[idx].center - rows[0].center;
        if (sheet.synced && !browsing()) scroll.setTarget(target);
        focus.setTarget(active);
        if (reset || (u.scrubbing && sheet.synced) || u.sound.reduceMotion || Math.abs(scroll.target - scroll.value) > height * 1.5f) {
            scroll.snap(scroll.target);
            focus.snap(active);
            reset = false;
        }
        float guideRatio = sheet.synced ? .395f : .15f;
        float guideY = y + height * guideRatio;
        float base = guideY - scroll.value - rows[0].center;
        boolean showGuide = browsing() && sheet.synced;
        int guideIdx = showGuide ? targetIndex() : -1;
        int guideMs = showGuide ? targetTimeMs() : -1;
        int acc = u.accent();

        // 淡淡的水平虚线指示线（位于歌词目标行中心轴，让跳转落点清晰可读）
        if (showGuide) {
            float lineEnd = x + w - 76;
            for (float dx = x; dx < lineEnd; dx += 10f) {
                float segW = Math.min(5f, lineEnd - dx);
                float t = clamp((dx - x) / Math.max(1f, lineEnd - x), 0f, 1f);
                float fade = 0.24f + 0.34f * (float) Math.sin(Math.PI * t);
                g.fill(dx, guideY - 0.6f, segW, 1.2f, 0.6f, withAlpha(acc, fade));
            }
        }

        int lo = 0, hi = rows.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (rows[mid].start + rows[mid].height + base < y - 36) lo = mid + 1;
            else hi = mid;
        }
        g.save();
        g.clip(0, y, u.w, height, 0);
        for (int i = lo; i < rows.length && base + rows[i].start < bottom + 36; i++) {
            Row row = rows[i];
            Lyrics.Line line = sheet.lines.get(i);
            float dist = i - focus.value;
            float wave = clamp(scroll.target - scroll.value, -64, 64) * clamp(dist * .09f, -.14f, .26f);
            float cy = base + row.center + wave;
            float near = sheet.synced ? Math.max(0, 1 - Math.abs(dist)) : 1;
            float guideNear = showGuide ? Math.max(0f, 1f - Math.abs(i - guideIdx)) : 0f;
            float edge = clamp(Math.min(cy - y, bottom - cy) / 56f, .05f, 1);
            float baseAlpha = showGuide ? .46f + guideNear * .48f + near * .10f : (.24f+.13f*clamp(1-Math.abs(dist)*.36f,0,1))*(1-near)+near;
            float alpha = edge * (sheet.synced ? Math.min(1f, baseAlpha) : .87f);
            float scale = sheet.synced ? (.916f + .084f * Math.max(near, guideNear * .78f)) : .89f;
            float ty = cy - row.height / 2 + 12;
            boolean word = i == active && line.marks != null;
            float cursor = word ? line.cursor(u.position+offsetMs, i + 1 < rows.length ? sheet.lines.get(i + 1).timeMs : u.length) : 0;
            g.save();
            g.scale(scale, scale, x, cy);
            float textMaxW = showGuide ? w - 72 : w + 1;
            for (Run run : row.primary) {
                int color = withAlpha(0xffffffff, word ? alpha * .52f : alpha);
                u.left(run.text, x, ty + pitch / 2, font, true, color, textMaxW);
                if (word && cursor > run.start) {
                    float lit=run.lit(cursor);
                    g.save();
                    g.clip(x - 1, ty, lit + 1, pitch, 0);
                    u.left(run.text, x, ty + pitch / 2, font, true, withAlpha(0xffffffff, edge), textMaxW);
                    g.restore();
                }
                ty += pitch;
            }
            for (Run t : row.translation) {
                u.left(t.text, x, ty + 13, 16, false, withAlpha(0xffffffff, alpha * .77f), textMaxW);
                ty += 23;
            }
            g.restore();
            if (sheet.synced && !zen) {
                float a = Math.max(y, cy - row.height / 2), b = Math.min(bottom, cy + row.height / 2);
                if (b > a) u.hit(x - 10, a, w + 20, b - a, "lyric:" + Math.max(0,line.timeMs-offsetMs), "跳到 " + Library.clock(line.timeMs));
            }
        }
        g.restore();

        // 一侧时间胶囊 + 点击跳转（以及底部「回到当前」快捷胶囊）
        if (showGuide && guideMs >= 0) {
            float pw = 68f, ph = 26f, px = x + w - pw, py = guideY - ph / 2f;
            u.glass(px, py, pw, ph, ph / 2f, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
            u.icon(Icons.PLAY, px + 13f, guideY, 9f, 0, acc);
            u.right(Library.clock(guideMs), px + pw - 9f, guideY, 11.5f, true, Theme.TEXT_PRIMARY, pw - 22f);
            u.hit(px - 8f, py - 10f, pw + 16f, ph + 20f, "lyric:" + guideMs, "跳到 " + Library.clock(guideMs));

            float rw = 90f, rh = 34f, rx = x + w - rw, ry = bottom - rh - 6f;
            u.glass(rx, ry, rw, rh, rh / 2f, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
            u.center("回到当前", rx + rw / 2f, ry + rh / 2f, 12.5f, true, Theme.TEXT_PRIMARY, rw - 12f);
            u.hit(rx - 6f, ry - 6f, rw + 12f, rh + 12f, "follow", "回到当前");
        }
    }
}
