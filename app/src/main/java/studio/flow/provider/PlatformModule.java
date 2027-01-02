package studio.flow.provider;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** Java 8 SPI. One instance per account. Run blocking operations off the UI thread.
 * Login handles are opaque, short-lived and local. Never expose cookies to views. */
public interface PlatformModule {
    enum Id { NETEASE, QQ, KUGOU, QISHUI }
    Id id();
    String displayName();

    final class Track {
        public final Id source;
        public final String id, title, artist, album, cover;
        public final long durationMs;
        public Track(Id source,String id,String title,String artist,String album,String cover,long durationMs) {
            this.source=Objects.requireNonNull(source);
            if(id==null || id.trim().isEmpty()) throw new IllegalArgumentException("missing id");
            this.id=id; this.title=title; this.artist=artist; this.album=album;
            this.cover=cover; this.durationMs=Math.max(0,durationMs);
        }
    }
    final class Playlist {
        public final String id, name, cover;
        public final boolean subscribed;
        public Playlist(String id,String name,String cover,boolean subscribed) {
            this.id=Objects.requireNonNull(id); this.name=name; this.cover=cover; this.subscribed=subscribed;
        }
    }
    enum Status { WAITING, CONFIRMED, EXPIRED, DENIED, CANCELLED }
    interface Account extends PlatformModule {
        String accountName() throws IOException; // null when signed out
        void logout() throws IOException;
        void cancel(String handle);
    }
    interface Qr extends Account {
        String startQr() throws IOException;
        String qrPayload(String handle) throws IOException;
        Status poll(String handle) throws IOException;
    }
    interface Sms extends Account {
        String requestCode(String phone) throws IOException;
        Status confirm(String handle,String code) throws IOException;
    }
    interface Search extends PlatformModule {
        List<Track> search(String query,int limit) throws IOException;
    }
    interface Library extends PlatformModule {
        List<Playlist> playlists() throws IOException;
        List<Track> tracks(String playlistId) throws IOException;
    }
    interface Favorites extends PlatformModule {
        List<Track> favorites() throws IOException;
        void favorite(String trackId,boolean selected) throws IOException;
    }
    interface Lyrics extends PlatformModule {
        String lrc(String trackId) throws IOException;
    }
    interface Playback extends PlatformModule {
        MusicProvider.StreamSource authorizedStream(String trackId,String quality) throws IOException;
    }
}
