package studio.flow.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import studio.flow.provider.OnlineTrack.Platform;

/**
 * 双平台账号授权管理模块（网易云音乐 / QQ 音乐）：
 * - 默认仅存于当前进程内存；
 * - 用户主动勾选“本机加密记住”后，使用 Android Keystore AES/GCM 硬件密钥加密保存在私有 SharedPreferences；
 * - 永不向日志或外部导出明文凭证。
 */
public final class AuthManager {
    public enum Status {
        SIGNED_OUT("未绑定"),
        CONFIGURED("已填入凭证"),
        VERIFIED("已验证绑定"),
        EXPIRED("凭证可能已过期");

        public final String label;
        Status(String label) { this.label = label; }
    }

    public static final class Session {
        public final Platform platform;
        public String cookie = "";
        public String nickname = "";
        public Status status = Status.SIGNED_OUT;
        public boolean persisted;

        Session(Platform platform) { this.platform = platform; }
    }

    private static final String PREFS = "auth-v1";
    private static final String KEY_ALIAS = "shangyin_auth_aes_v1";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static AuthManager INSTANCE;

    private final Session netease = new Session(Platform.NETEASE);
    private final Session qq = new Session(Platform.QQ);
    private SharedPreferences prefs;
    private long accountRevision;
    public synchronized long accountRevision(){return accountRevision;}

    private AuthManager() {}

    public static synchronized AuthManager get(Context ctx) {
        if (INSTANCE == null) {
            INSTANCE = new AuthManager();
        }
        if (ctx != null && INSTANCE.prefs == null) {
            INSTANCE.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, 0);
            INSTANCE.loadPersisted(Platform.NETEASE);
            INSTANCE.loadPersisted(Platform.QQ);
        }
        return INSTANCE;
    }

    public synchronized Session session(Platform platform) {
        return platform == Platform.NETEASE ? netease : qq;
    }

    public synchronized String cookie(Platform platform) {
        return session(platform).cookie;
    }

    public synchronized boolean hasAccount(Platform platform) {
        return !session(platform).cookie.isEmpty();
    }

    public synchronized void save(Platform platform, String rawCookie, String nickname,
                                  boolean verified, boolean persistEncrypted) {
        Session s = session(platform);
        String c = rawCookie == null ? "" : rawCookie.trim();
        if(!s.cookie.equals(c))accountRevision++;
        s.cookie = c;
        s.nickname = nickname == null ? "" : nickname.trim();
        s.status = c.isEmpty() ? Status.SIGNED_OUT : (verified ? Status.VERIFIED : Status.CONFIGURED);
        s.persisted = persistEncrypted && !c.isEmpty();

        if (prefs == null) return;
        String p = platform.name().toLowerCase(java.util.Locale.ROOT);
        SharedPreferences.Editor ed = prefs.edit();
        if (s.persisted) {
            String enc = encrypt(c);
            if (!enc.isEmpty()) {
                ed.putString(p + "_cookie_enc", enc)
                  .putString(p + "_nick", s.nickname)
                  .putString(p + "_status", s.status.name());
            } else {
                // 加密失败时安全退回仅本次内存，绝不存明文
                s.persisted = false;
                ed.remove(p + "_cookie_enc").remove(p + "_nick").remove(p + "_status");
            }
        } else {
            ed.remove(p + "_cookie_enc").remove(p + "_nick").remove(p + "_status");
        }
        ed.apply();
    }

    public synchronized void markExpired(Platform platform) {
        Session s = session(platform);
        if (!s.cookie.isEmpty()) {
            s.status = Status.EXPIRED;
            if (prefs != null && s.persisted) {
                prefs.edit().putString(platform.name().toLowerCase(java.util.Locale.ROOT) + "_status", s.status.name()).apply();
            }
        }
    }

    public synchronized void clear(Platform platform) {
        Session s = session(platform);
        if(!s.cookie.isEmpty())accountRevision++;
        s.cookie = "";
        s.nickname = "";
        s.status = Status.SIGNED_OUT;
        s.persisted = false;
        if (prefs != null) {
            String p = platform.name().toLowerCase(java.util.Locale.ROOT);
            prefs.edit().remove(p + "_cookie_enc").remove(p + "_nick").remove(p + "_status").apply();
        }
    }

    public synchronized String badge(Platform platform) {
        Session s = session(platform);
        if (s.cookie.isEmpty()) return "未绑定";
        if (!s.nickname.isEmpty()) return s.nickname + "（" + s.status.label + "）";
        return s.status.label;
    }

    public static String mask(String cookie) {
        if (cookie == null || cookie.isEmpty()) return "未填写";
        if (cookie.length() <= 10) return "******";
        return cookie.substring(0, 4) + "…" + cookie.substring(cookie.length() - 4);
    }

    private void loadPersisted(Platform platform) {
        if (prefs == null) return;
        String p = platform.name().toLowerCase(java.util.Locale.ROOT);
        String enc = prefs.getString(p + "_cookie_enc", "");
        if (enc == null || enc.isEmpty()) return;
        String plain = decrypt(enc);
        if (plain.isEmpty()) return;
        Session s = session(platform);
        s.cookie = plain;
        s.nickname = prefs.getString(p + "_nick", "");
        String st = prefs.getString(p + "_status", Status.CONFIGURED.name());
        try { s.status = Status.valueOf(st); } catch (Exception e) { s.status = Status.CONFIGURED; }
        s.persisted = true;
    }

    private static SecretKey secretKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            gen.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
            return gen.generateKey();
        }
        return ((KeyStore.SecretKeyEntry) ks.getEntry(KEY_ALIAS, null)).getSecretKey();
    }

    private static String encrypt(String plain) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey());
            byte[] iv = cipher.getIV();
            byte[] body = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[1 + iv.length + body.length];
            out[0] = (byte) iv.length;
            System.arraycopy(iv, 0, out, 1, iv.length);
            System.arraycopy(body, 0, out, 1 + iv.length, body.length);
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private static String decrypt(String encoded) {
        try {
            byte[] raw = Base64.decode(encoded, Base64.NO_WRAP);
            if (raw.length < 14) return "";
            int ivLen = raw[0] & 0xff;
            if (ivLen < 12 || ivLen > 16 || raw.length <= 1 + ivLen) return "";
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), new GCMParameterSpec(128, raw, 1, ivLen));
            byte[] plain = cipher.doFinal(raw, 1 + ivLen, raw.length - 1 - ivLen);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
