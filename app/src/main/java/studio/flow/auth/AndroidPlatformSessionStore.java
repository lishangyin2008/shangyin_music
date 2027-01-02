package studio.flow.auth;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;
import studio.flow.provider.PlatformModule;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.StoredSession;

/**
 * 新平台模块（酷狗 / 汽水等）的本机硬件密钥加密会话存储。
 *
 * 合规参考：
 * - 商隐音乐既有 studio.flow.auth.AuthManager（独立密钥别名与偏好文件，不干扰网易云/QQ）。
 * - raclen/AnhePlayer-Mobile@df8d0b7f (GPL-3.0) KugouSessionStore / QishuiAccountStore：
 *   解密失败或密钥库失效时立即清除不可解密密文，绝不退回明文存储或向日志打印凭据。
 */
public final class AndroidPlatformSessionStore implements PlatformModule.SessionStore {
    private static final String PREFS = "platform-sessions-v1";
    private static final String KEY_ALIAS = "shangyin_platform_session_v1";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";

    private final SharedPreferences prefs;

    public AndroidPlatformSessionStore(Context context) {
        if (context == null) throw new IllegalArgumentException("missing context");
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public synchronized StoredSession read(Id id) {
        if (id == null) return null;
        String key = prefKey(id);
        String encoded = prefs.getString(key, null);
        if (encoded == null || encoded.isEmpty()) return null;
        try {
            String plain = decrypt(encoded);
            if (plain == null || plain.isEmpty()) {
                prefs.edit().remove(key).commit();
                return null;
            }
            JSONObject obj = new JSONObject(plain);
            StoredSession session = new StoredSession(
                    obj.optString("scope", ""),
                    obj.optString("token", ""),
                    obj.optString("uid", ""),
                    obj.optString("name", ""),
                    obj.optLong("expiresAtMs", 0L),
                    obj.optLong("savedAtMs", 0L)
            );
            if (!session.usable()) {
                prefs.edit().remove(key).commit();
                return null;
            }
            return session;
        } catch (Exception e) {
            // 换机、备份恢复或 Keystore 丢失导致解密失败时立即删除坏密文，不泄露异常详情
            prefs.edit().remove(key).commit();
            return null;
        }
    }

    @Override
    public synchronized boolean write(Id id, StoredSession session) {
        if (id == null || session == null || !session.usable()) {
            if (id != null) clear(id);
            return false;
        }
        try {
            JSONObject obj = new JSONObject();
            obj.put("scope", session.accountScope);
            obj.put("token", session.token);
            obj.put("uid", session.uid);
            obj.put("name", session.accountName);
            obj.put("expiresAtMs", session.expiresAtMs);
            obj.put("savedAtMs", session.savedAtMs);
            String encrypted = encrypt(obj.toString());
            if (encrypted.isEmpty()) {
                // 加密失败时严禁明文落盘，并移除旧值防止错位
                prefs.edit().remove(prefKey(id)).commit();
                return false;
            }
            return prefs.edit().putString(prefKey(id), encrypted).commit();
        } catch (Exception e) {
            prefs.edit().remove(prefKey(id)).commit();
            return false;
        }
    }

    @Override
    public synchronized void clear(Id id) {
        if (id == null) return;
        prefs.edit().remove(prefKey(id)).commit();
    }

    public synchronized void clearAll() {
        prefs.edit().clear().commit();
    }

    private static String prefKey(Id id) {
        return "session_" + id.name().toLowerCase(Locale.ROOT);
    }

    private static SecretKey secretKey() throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        if (!ks.containsAlias(KEY_ALIAS)) {
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
            gen.init(new KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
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
