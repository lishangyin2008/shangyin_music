package studio.flow;

import studio.flow.Library.Song;
import studio.flow.PerceptualPalette.Swatch;

/** Three palette endpoints only. The deck follows the finger, the player follows the track. */
final class CoverLight {
    interface Source { Swatch get(Song song); }
    Source source;
    private static final Swatch[] BUILTIN = new Swatch[Theme.AMBIENT.length];
    static {
        for (int i = 0; i < BUILTIN.length; i++)
            BUILTIN[i] = new Swatch(Theme.AMBIENT[i], Theme.COVER_ACCENT[i], Theme.COVER_GLOW[i]);
    }

    private static final class Tone {
        final Spring mix = Spring.fromResponse(1, .40f, 1, .003f);
        Song song;
        Swatch target;
        int startSky, startGlow, startAccent, sky, glow, accent;

        void bind(Song next, Swatch color, boolean snap) {
            if (target != color) {
                startSky = sky;
                startGlow = glow;
                startAccent = accent;
                mix.snap(target == null || snap ? 1 : 0);
                mix.setTarget(1);
                target = color;
            }
            song = next;
            if (snap) mix.snap(1);
            sky = Spring.lerpColor(startSky, target.ambient, mix.value);
            glow = Spring.lerpColor(startGlow, target.glow, mix.value);
            accent = Spring.lerpColor(startAccent, target.accent, mix.value);
        }
    }

    private Tone left = new Tone(), right = new Tone();
    private final Tone track = new Tone();
    int sky = Theme.AMBIENT[0], glow = Theme.COVER_GLOW[0], accent = Theme.COVER_ACCENT[0];

    private Swatch lookup(Song song) {
        Swatch color = source == null ? null : source.get(song);
        if (color != null) return color;
        return song.art >= 0 ? BUILTIN[Studio.artIndex(song)] : PerceptualPalette.NEUTRAL;
    }

    boolean moving() { return !track.mix.settled() || !left.mix.settled() || !right.mix.settled(); }

    boolean step(float dt, Studio u) {
        if (u.sound.reduceMotion || !moving()) return false;
        return track.mix.step(dt, u.playerFx) | left.mix.step(dt, u.homeFx) | right.mix.step(dt, u.homeFx);
    }

    void prepare(Studio u) {
        Song playing = u.lib.now();
        boolean still = u.sound.reduceMotion;
        Swatch current = lookup(playing);
        track.bind(playing, current, still);
        int n = u.lib.deck.size();
        float pos = u.resolvedDeckPos(n);
        int base = (int)Math.floor(pos);
        Song a = n == 0 ? playing : u.lib.songs.get(u.lib.deck.get(Studio.wrapIndex(base,n)));
        Song b = n == 0 ? playing : u.lib.songs.get(u.lib.deck.get(Studio.wrapIndex(base+1,n)));
        // Carry a pending thumbnail fade across a deck boundary, in either direction.
        if (right.song == a || left.song == b) {
            Tone swap = left; left = right; right = swap;
        }
        Swatch first = a == playing ? current : lookup(a);
        Swatch second = b == a ? first : b == playing ? current : lookup(b);
        left.bind(a, first, still || a != left.song);
        right.bind(b, second, still || b != right.song);
        float t = pos - base, p = u.w > u.h || n == 0 ? 1 : u.resolvedPlayer();
        sky = Spring.lerpColor(Spring.lerpColor(left.sky, right.sky, t), track.sky, p);
        glow = Spring.lerpColor(Spring.lerpColor(left.glow, right.glow, t), track.glow, p);
        accent = Spring.lerpColor(Spring.lerpColor(left.accent, right.accent, t), track.accent, p);
    }

    int shadow(Song song) {
        return song == left.song ? left.glow : song == right.song ? right.glow : glow;
    }
}
