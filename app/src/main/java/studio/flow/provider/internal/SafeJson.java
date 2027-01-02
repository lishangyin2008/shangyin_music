package studio.flow.provider.internal;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 轻量 RFC 8259 JSON 解析器（纯 Java 8，零外部依赖）。
 * 数字保留原始文本，避免 19 位雪花 ID 或带前导零的字符串 ID 精度失真。
 */
public final class SafeJson {
    private static final int MAX_DEPTH = 32;
    private static final int MAX_LENGTH = 4 * 1024 * 1024;

    private final String s;
    private int i;

    private SafeJson(String s) {
        this.s = s;
    }

    public static final class RawNumber {
        public final String text;
        public RawNumber(String text) { this.text = text; }

        public Long toNullableLong() {
            try { return Long.valueOf(Long.parseLong(text)); }
            catch (NumberFormatException e) {
                return null;
            }
        }

        public long toLong(long fallback) {
            Long exact = toNullableLong();
            if (exact != null) return exact.longValue();
            try { return (long) Double.parseDouble(text); }
            catch (NumberFormatException ex) { return fallback; }
        }

        @Override public String toString() { return text; }
    }

    public static Object parse(String text) throws IOException {
        if (text == null || text.trim().isEmpty()) {
            throw new IOException("响应为空");
        }
        if (text.length() > MAX_LENGTH) {
            throw new IOException("响应体过大");
        }
        SafeJson p = new SafeJson(text);
        p.skipWs();
        Object v = p.readValue(0);
        p.skipWs();
        if (p.i != p.s.length()) {
            throw new IOException("响应 JSON 格式错误");
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : Collections.<String, Object>emptyMap();
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asArray(Object v) {
        return v instanceof List ? (List<Object>) v : Collections.<Object>emptyList();
    }

    public static Map<String, Object> obj(Map<String, Object> parent, String key) {
        if (parent == null || key == null) return Collections.emptyMap();
        Object v = parent.get(key);
        return v instanceof Map ? asObject(v) : Collections.<String, Object>emptyMap();
    }

    public static Map<String, Object> optObj(Map<String, Object> parent, String key) {
        if (parent == null || key == null) return null;
        Object v = parent.get(key);
        return v instanceof Map ? asObject(v) : null;
    }

    public static List<Object> optArr(Map<String, Object> parent, String key) {
        if (parent == null || key == null) return null;
        Object v = parent.get(key);
        return v instanceof List ? asArray(v) : null;
    }

    public static String str(Map<String, Object> obj, String key) {
        if (obj == null || key == null) return "";
        Object v = obj.get(key);
        if (v == null) return "";
        if (v instanceof String) return (String) v;
        if (v instanceof RawNumber) return ((RawNumber) v).text;
        return String.valueOf(v);
    }

    public static String firstStr(Map<String, Object> obj, String... keys) {
        if (obj == null || keys == null) return "";
        for (String key : keys) {
            String value = str(obj, key).trim();
            if (!value.isEmpty() && !"null".equals(value)) {
                return value;
            }
        }
        return "";
    }

    /** 完整保留字符串 ID、前导零及 19 位雪花数字原始文本。 */
    public static String idStr(Map<String, Object> obj, String key) {
        if (obj == null || key == null) return "";
        Object v = obj.get(key);
        if (v instanceof String) return (String) v;
        if (v instanceof RawNumber) return ((RawNumber) v).text;
        return "";
    }

    public static String firstIdStr(Map<String, Object> obj, String... keys) {
        if (obj == null || keys == null) return "";
        for (String key : keys) {
            String value = idStr(obj, key).trim();
            if (!value.isEmpty() && !"null".equals(value)) {
                return value;
            }
        }
        return "";
    }

    public static Long nullableLong(Map<String, Object> obj, String key) {
        if (obj == null || key == null) return null;
        Object v = obj.get(key);
        if (v instanceof RawNumber) return ((RawNumber) v).toNullableLong();
        if (v instanceof String) {
            String trimmed = ((String) v).trim();
            if (trimmed.isEmpty() || "null".equals(trimmed)) return null;
            try { return Long.valueOf(Long.parseLong(trimmed)); }
            catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    public static long longVal(Map<String, Object> obj, String key, long fallback) {
        if (obj == null || key == null) return fallback;
        Object v = obj.get(key);
        if (v instanceof RawNumber) return ((RawNumber) v).toLong(fallback);
        if (v instanceof String) {
            try { return Long.parseLong(((String) v).trim()); }
            catch (NumberFormatException ignored) { return fallback; }
        }
        return fallback;
    }

    public static Boolean nullableBool(Map<String, Object> obj, String key) {
        if (obj == null || key == null) return null;
        Object v = obj.get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof RawNumber) {
            if ("1".equals(((RawNumber) v).text)) return Boolean.TRUE;
            if ("0".equals(((RawNumber) v).text)) return Boolean.FALSE;
            return null;
        }
        if (v instanceof String) {
            String s = ((String) v).trim().toLowerCase(java.util.Locale.ROOT);
            if ("true".equals(s) || "1".equals(s)) return Boolean.TRUE;
            if ("false".equals(s) || "0".equals(s)) return Boolean.FALSE;
        }
        return null;
    }

    public static boolean bool(Map<String, Object> obj, String key, boolean fallback) {
        Boolean parsed = nullableBool(obj, key);
        return parsed == null ? fallback : parsed.booleanValue();
    }

    public static String quote(String s) {
        String value = s == null ? "" : s;
        StringBuilder out = new StringBuilder(value.length() + 8);
        out.append('"');
        for (int idx = 0; idx < value.length(); idx++) {
            char c = value.charAt(idx);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        out.append('"');
        return out.toString();
    }

    private Object readValue(int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("JSON 嵌套过深");
        skipWs();
        if (i >= s.length()) throw new IOException("JSON 提前结束");
        char c = s.charAt(i);
        if (c == '{') return readObject(depth + 1);
        if (c == '[') return readArray(depth + 1);
        if (c == '"') return readString();
        if (c == 't') return expect("true", Boolean.TRUE);
        if (c == 'f') return expect("false", Boolean.FALSE);
        if (c == 'n') return expect("null", null);
        if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
        throw new IOException("JSON 非法字符");
    }

    private Map<String, Object> readObject(int depth) throws IOException {
        i++;
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        skipWs();
        if (peek('}')) { i++; return map; }
        while (true) {
            skipWs();
            if (!peek('"')) throw new IOException("JSON 对象键必须是字符串");
            String key = readString();
            skipWs();
            if (!consume(':')) throw new IOException("JSON 对象缺少冒号");
            Object val = readValue(depth);
            map.put(key, val);
            skipWs();
            if (consume('}')) return map;
            if (!consume(',')) throw new IOException("JSON 对象缺少分隔符");
        }
    }

    private List<Object> readArray(int depth) throws IOException {
        i++;
        ArrayList<Object> list = new ArrayList<>();
        skipWs();
        if (peek(']')) { i++; return list; }
        while (true) {
            list.add(readValue(depth));
            skipWs();
            if (consume(']')) return list;
            if (!consume(',')) throw new IOException("JSON 数组缺少分隔符");
        }
    }

    private String readString() throws IOException {
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (i >= s.length()) throw new IOException("JSON 转义未结束");
                char e = s.charAt(i++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw new IOException("JSON Unicode 转义不完整");
                        int code = Integer.parseInt(s.substring(i, i + 4), 16);
                        i += 4;
                        sb.append((char) code);
                        break;
                    default: throw new IOException("JSON 非法转义");
                }
            } else if (c < 0x20) {
                throw new IOException("JSON 字符串含控制字符");
            } else {
                sb.append(c);
            }
        }
        throw new IOException("JSON 字符串未闭合");
    }

    private RawNumber readNumber() throws IOException {
        int start = i;
        if (peek('-')) i++;
        if (i >= s.length()) throw new IOException("JSON 数字不完整");
        if (peek('0')) {
            i++;
        } else if (s.charAt(i) >= '1' && s.charAt(i) <= '9') {
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        } else {
            throw new IOException("JSON 数字格式错误");
        }
        if (peek('.')) {
            i++;
            if (i >= s.length() || !Character.isDigit(s.charAt(i))) throw new IOException("JSON 小数不完整");
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        }
        if (peek('e') || peek('E')) {
            i++;
            if (peek('+') || peek('-')) i++;
            if (i >= s.length() || !Character.isDigit(s.charAt(i))) throw new IOException("JSON 指数不完整");
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        }
        return new RawNumber(s.substring(start, i));
    }

    private Object expect(String literal, Object value) throws IOException {
        if (s.startsWith(literal, i)) {
            i += literal.length();
            return value;
        }
        throw new IOException("JSON 字面量错误");
    }

    private void skipWs() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') i++;
            else break;
        }
    }

    private boolean peek(char c) {
        return i < s.length() && s.charAt(i) == c;
    }

    private boolean consume(char c) {
        if (peek(c)) { i++; return true; }
        return false;
    }
}
