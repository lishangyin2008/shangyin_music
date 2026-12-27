package studio.flow.provider;

import java.io.IOException;
import java.util.List;

/** 音乐平台统一接口契约（网易云 / QQ 音乐均独立实现此接口）。 */
public interface MusicProvider {
    final class StreamSource {
        public final String url;
        public final String level;
        public final String ext;
        public final int br;
        public final boolean fellBack;

        public StreamSource(String url, String level, String ext, int br, boolean fellBack) {
            this.url = url == null ? "" : url;
            this.level = level == null ? "" : level;
            this.ext = ext == null ? "" : ext;
            this.br = br;
            this.fellBack = fellBack;
        }
    }

    OnlineTrack.Platform platform();

    String displayName();

    List<OnlineTrack> search(String keyword, int limit, String cookie) throws IOException;

    StreamSource resolve(OnlineTrack track, String cookie, String level, String format) throws IOException;
}
