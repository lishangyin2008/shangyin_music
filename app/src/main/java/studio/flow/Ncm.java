package studio.flow;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Streaming .ncm container reader, adapted from taurusxin/ncmdump (MIT)
 * and qaralotte/ncmdump (MIT). Only the AES key schedule and the per-byte
 * audio mask are kept; tags are written by the caller's library metadata.
 */
final class Ncm {
    private static final byte[] MAGIC = {0x43,0x54,0x45,0x4E,0x46,0x44,0x41,0x4D};
    private static final byte[] CORE_KEY = {0x68,0x7A,0x48,0x52,0x41,0x6D,0x73,0x6F,0x35,0x6B,0x49,0x6E,0x62,0x61,0x78,0x57};
    private static final byte[] META_KEY = {0x23,0x31,0x34,0x6C,0x6A,0x6B,0x5F,0x21,0x5C,0x5D,0x26,0x30,0x55,0x3C,0x27,0x28};
    private static final int IO_CHUNK = 64 * 1024;
    private static final long MAX_KEY = 1024 * 1024;
    private static final long MAX_META = 16 * 1024 * 1024;
    private static final long MAX_COVER_FRAME = 256L * 1024 * 1024;

    static final class Result {
        File file;
        String ext = "";
        String title = "";
        String artist = "";
        String album = "";
        int durationMs;
        int bitrate;
    }

    private Ncm() {}

    static boolean isNcm(File file) {
        try (InputStream in = new FileInputStream(file)) {
            return Arrays.equals(readFully(in, 8), MAGIC);
        } catch (IOException e) {
            return false;
        }
    }

    static String sniff(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[16];
            int n = readUpTo(in, head);
            return sniff(head, n);
        } catch (IOException e) {
            return "";
        }
    }

    static String sniff(byte[] b, int n) {
        if (n >= 4 && b[0] == 'f' && b[1] == 'L' && b[2] == 'a' && b[3] == 'C') return "flac";
        if (n >= 3 && b[0] == 'I' && b[1] == 'D' && b[2] == '3') return "mp3";
        if (n >= 2 && (b[0] & 0xff) == 0xff && (b[1] & 0xe0) == 0xe0) return "mp3";
        if (n >= 8 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') return "m4a";
        if (n >= 4 && b[0] == 'O' && b[1] == 'g' && b[2] == 'g' && b[3] == 'S') return "ogg";
        if (n >= 4 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F') return "wav";
        return "";
    }

    static String mime(String ext) {
        if ("flac".equals(ext)) return "audio/flac";
        if ("m4a".equals(ext)) return "audio/mp4";
        if ("ogg".equals(ext)) return "audio/ogg";
        if ("wav".equals(ext)) return "audio/wav";
        return "audio/mpeg";
    }

    /**
     * Decrypt a complete .ncm stream into a temporary audio file in outDir.
     * The caller owns the returned file and should delete it after copying it
     * to the user's chosen document tree.
     */
    static Result decrypt(InputStream raw, File outDir, String fallbackName) throws IOException {
        if (outDir == null || (!outDir.exists() && !outDir.mkdirs())) throw new IOException("无法创建缓存目录");
        InputStream in = raw instanceof BufferedInputStream ? raw : new BufferedInputStream(raw, IO_CHUNK);
        byte[] magic = readFully(in, 8);
        if (!Arrays.equals(magic, MAGIC)) throw new IOException("不是有效的 NCM 文件");
        skipFully(in, 2);
        long keyLen = readU32(in);
        if (keyLen < 1 || keyLen > MAX_KEY) throw new IOException("NCM 密钥区长度异常");
        byte[] keyData = readFully(in, (int) keyLen);
        for (int i = 0; i < keyData.length; i++) keyData[i] ^= 0x64;
        byte[] decodedKey;
        try {
            decodedKey = aesDecrypt(keyData, CORE_KEY);
        } catch (GeneralSecurityException e) {
            throw new IOException("NCM 密钥解密失败", e);
        }
        String prefix = new String(decodedKey, 0, Math.min(17, decodedKey.length), StandardCharsets.UTF_8);
        if (decodedKey.length <= 17 || !"neteasecloudmusic".equals(prefix)) throw new IOException("NCM 密钥格式不符");
        byte[] mask = mask(Arrays.copyOfRange(decodedKey, 17, decodedKey.length));

        long metaLen = readU32(in);
        if (metaLen > MAX_META) throw new IOException("NCM 元数据过大");
        String metaJson = null;
        if (metaLen > 0) {
            byte[] meta = readFully(in, (int) metaLen);
            for (int i = 0; i < meta.length; i++) meta[i] ^= 0x63;
            if (meta.length > 22) {
                try {
                    byte[] enc = Base64.getMimeDecoder().decode(Arrays.copyOfRange(meta, 22, meta.length));
                    byte[] plain = aesDecrypt(enc, META_KEY);
                    String text = new String(plain, StandardCharsets.UTF_8);
                    if (text.startsWith("music:")) metaJson = text.substring(6);
                } catch (Exception ignored) {
                    // The audio stream remains decryptable when metadata is damaged.
                }
            }
        }
        skipFully(in, 5);
        long frameLen = readU32(in);
        long coverLen = readU32(in);
        if (coverLen > frameLen || frameLen > MAX_COVER_FRAME) throw new IOException("NCM 封面区长度异常");
        skipFully(in, coverLen);
        skipFully(in, frameLen - coverLen);

        Result result = new Result();
        Map<String, Object> meta = parseMetadata(metaJson);
        result.title = string(meta, "musicName");
        result.album = string(meta, "album");
        result.artist = artists(meta);
        result.durationMs = number(meta, "duration");
        result.bitrate = number(meta, "bitrate") / 1000;
        fallbackName(result, fallbackName);

        File output = File.createTempFile("flow-ncm-", ".part", outDir);
        boolean ok = false;
        try (FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[IO_CHUNK];
            int n = in.read(buffer);
            if (n <= 0) throw new IOException("NCM 中没有音频数据");
            for (int i = 0; i < n; i++) buffer[i] ^= mask[i & 255];
            result.ext = sniff(buffer, n);
            if (result.ext.isEmpty()) {
                String format = string(meta, "format").toLowerCase(Locale.ROOT);
                if (format.equals("mp3") || format.equals("flac") || format.equals("m4a") || format.equals("mp4") || format.equals("ogg")) {
                    result.ext = format.equals("mp4") ? "m4a" : format;
                }
            }
            if (result.ext.isEmpty()) throw new IOException("无法识别 NCM 内的音频格式");
            out.write(buffer, 0, n);
            int offset = n & 255;
            while ((n = in.read(buffer)) > 0) {
                for (int i = 0; i < n; i++) buffer[i] ^= mask[(offset + i) & 255];
                out.write(buffer, 0, n);
                offset = (offset + n) & 255;
            }
            ok = true;
            result.file = output;
            return result;
        } finally {
            if (!ok) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
            }
        }
    }

    private static void fallbackName(Result r, String raw) {
        if (!r.title.isEmpty()) return;
        String base = raw == null ? "" : raw.replaceFirst("(?i)\\.ncm$", "").trim();
        int split = base.indexOf(" - ");
        if (split > 0) {
            r.artist = base.substring(0, split).trim();
            r.title = base.substring(split + 3).trim();
        } else {
            r.title = base;
        }
        if (r.title.isEmpty()) r.title = "未命名音频";
    }

    private static byte[] mask(byte[] key) {
        byte[] box = new byte[256];
        for (int i = 0; i < 256; i++) box[i] = (byte) i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + (box[i] & 255) + (key[i % key.length] & 255)) & 255;
            byte swap = box[i]; box[i] = box[j]; box[j] = swap;
        }
        byte[] out = new byte[256];
        for (int i = 0; i < 256; i++) {
            int index = (i + 1) & 255;
            int a = box[index] & 255;
            out[i] = box[(a + (box[(a + index) & 255] & 255)) & 255];
        }
        return out;
    }

    private static byte[] aesDecrypt(byte[] data, byte[] key) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"));
        return cipher.doFinal(data);
    }

    private static long readU32(InputStream in) throws IOException {
        byte[] b = readFully(in, 4);
        return (b[0] & 255L) | ((b[1] & 255L) << 8) | ((b[2] & 255L) << 16) | ((b[3] & 255L) << 24);
    }

    private static byte[] readFully(InputStream in, int n) throws IOException {
        byte[] b = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(b, off, n - off);
            if (r < 0) throw new EOFException("NCM 文件不完整");
            off += r;
        }
        return b;
    }

    private static int readUpTo(InputStream in, byte[] b) throws IOException {
        int off = 0;
        while (off < b.length) {
            int r = in.read(b, off, b.length - off);
            if (r < 0) break;
            off += r;
        }
        return off;
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        if (n < 0) throw new IOException("NCM 字段长度异常");
        long left = n;
        while (left > 0) {
            long s = in.skip(left);
            if (s > 0) { left -= s; continue; }
            if (in.read() < 0) throw new EOFException("NCM 文件不完整");
            left--;
        }
    }

    private static String string(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    private static int number(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v instanceof Number ? (int) Math.min(Integer.MAX_VALUE, ((Number) v).longValue()) : 0;
    }

    private static String artists(Map<String, Object> map) {
        Object v = map.get("artist");
        if (!(v instanceof List)) return "";
        StringBuilder out = new StringBuilder();
        for (Object item : (List<?>) v) {
            String name = "";
            if (item instanceof List && !((List<?>) item).isEmpty()) name = String.valueOf(((List<?>) item).get(0));
            else if (item instanceof Map) name = String.valueOf(((Map<?, ?>) item).get("name"));
            if (name == null || name.isEmpty() || "null".equals(name)) continue;
            if (out.length() > 0) out.append(" / ");
            out.append(name);
        }
        return out.toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseMetadata(String json) {
        if (json == null || json.isEmpty()) return Collections.emptyMap();
        try {
            Object value = new Json(json).value();
            return value instanceof Map ? (Map<String, Object>) value : Collections.<String, Object>emptyMap();
        } catch (RuntimeException e) {
            return Collections.emptyMap();
        }
    }

    /** Small JSON reader for the NCM music: object (uses only JDK classes). */
    private static final class Json {
        private final String s;
        private int i;
        Json(String s) { this.s = s; }
        Object value() {
            ws();
            if (i >= s.length()) throw error();
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' && s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (c == 'f' && s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (c == 'n' && s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }
        private Map<String, Object> object() {
            Map<String, Object> out = new LinkedHashMap<>();
            i++; ws();
            if (peek('}')) { i++; return out; }
            while (true) {
                ws(); if (!peek('"')) throw error();
                String key = string(); ws();
                if (!peek(':')) throw error(); i++;
                out.put(key, value()); ws();
                if (peek(',')) { i++; continue; }
                if (peek('}')) { i++; return out; }
                throw error();
            }
        }
        private List<Object> array() {
            List<Object> out = new ArrayList<>();
            i++; ws();
            if (peek(']')) { i++; return out; }
            while (true) {
                out.add(value()); ws();
                if (peek(',')) { i++; continue; }
                if (peek(']')) { i++; return out; }
                throw error();
            }
        }
        private String string() {
            StringBuilder out = new StringBuilder();
            i++;
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return out.toString();
                if (c != '\\') { out.append(c); continue; }
                if (i >= s.length()) throw error();
                char e = s.charAt(i++);
                switch (e) {
                    case '"': case '\\': case '/': out.append(e); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw error();
                        try { out.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); }
                        catch (NumberFormatException ex) { throw error(); }
                        i += 4; break;
                    default: throw error();
                }
            }
            throw error();
        }
        private Object number() {
            int start = i;
            while (i < s.length() && "-+0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw error();
            String n = s.substring(start, i);
            try {
                if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.valueOf(n);
                return Double.valueOf(n);
            } catch (NumberFormatException e) { throw error(); }
        }
        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private boolean peek(char c) { return i < s.length() && s.charAt(i) == c; }
        private RuntimeException error() { return new IllegalArgumentException("bad json at " + i); }
    }
}
