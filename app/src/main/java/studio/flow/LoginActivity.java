package studio.flow;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import studio.flow.auth.AuthManager;
import studio.flow.provider.OnlineTrack;

/**
 * 应用内官方网页登录页（支持网易云扫码 / 手机号验证码登录，QQ 音乐 QQ / 微信扫码登录）：
 * - 用户在官方登录界面内自行完成扫码、短信验证码或安全校验，无需抓包抄写 Cookie；
 * - 严格限定仅读取 music.163.com / y.qq.com 目标站点 Cookie；
 * - 绑定后交由 AuthManager 管理（默认仅存本次内存，可选 Keystore 加密保存）。
 */
public final class LoginActivity extends Activity {
    static final String EXTRA_PLATFORM = "platform";
    static final String EXTRA_PERSIST = "persist";
    private static final String DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private OnlineTrack.Platform platform;
    private boolean persist;
    private boolean desktopMode = true;
    private WebView webView;
    private TextView statusText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Object backCallback;
    private boolean finished;

    private final Runnable probeCookie = new Runnable() {
        @Override public void run() {
            if (finished || isFinishing() || isDestroyed()) return;
            String found = extractTargetCookie();
            if (!found.isEmpty()) {
                statusText.setText("已检测到登录态，点右上角「完成绑定」即可生效");
                statusText.setTextColor(Studio.GREEN);
            }
            handler.postDelayed(this, 1500);
        }
    };

    private void handleBack() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else finish();
    }

    @Override public void onBackPressed() {
        handleBack();
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if(Prefs.get(this).globalSourceOrder==3){
            android.widget.Toast.makeText(this,"仅本地模式下无法登录",android.widget.Toast.LENGTH_SHORT).show();
            finish();return;
        }
        String p = getIntent().getStringExtra(EXTRA_PLATFORM);
        platform = "QQ".equalsIgnoreCase(p) ? OnlineTrack.Platform.QQ : OnlineTrack.Platform.NETEASE;
        persist = getIntent().getBooleanExtra(EXTRA_PERSIST, false);

        if (Build.VERSION.SDK_INT >= 33) {
            android.window.OnBackInvokedCallback cb = this::handleBack;
            backCallback = cb;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        }

        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff0b101a);
        // 适配 Android 15 (targetSdk 35) 强制边到边，避开状态栏、挖孔与手势条
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int l = 0, t = 0, r = 0, b = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = bars.left; t = bars.top; r = bars.right; b = bars.bottom;
            } else {
                l = ins.getSystemWindowInsetLeft();
                t = ins.getSystemWindowInsetTop();
                r = ins.getSystemWindowInsetRight();
                b = ins.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return ins;
        });

        // 顶部简洁操作栏
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding((int) (8 * d), (int) (10 * d), (int) (8 * d), (int) (8 * d));
        bar.setBackgroundColor(0xff141926);

        Button backBtn = navBtn("关闭", Studio.SECOND);
        backBtn.setOnClickListener(v -> finish());
        bar.addView(backBtn);

        TextView title = new TextView(this);
        title.setText(platform == OnlineTrack.Platform.NETEASE ? "网易云登录" : "QQ 音乐登录");
        title.setTextColor(Studio.WHITE);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button modeBtn = navBtn("切换移动版", Studio.BLUE);
        modeBtn.setOnClickListener(v -> {
            desktopMode = !desktopMode;
            modeBtn.setText(desktopMode ? "切换移动版" : "切换扫码版");
            applyUa();
            webView.loadUrl(startUrl());
        });
        bar.addView(modeBtn);

        Button doneBtn = navBtn("完成绑定", Studio.GREEN);
        doneBtn.setOnClickListener(v -> tryComplete());
        bar.addView(doneBtn);
        root.addView(bar);

        statusText = new TextView(this);
        statusText.setText(platform == OnlineTrack.Platform.NETEASE
            ? "请在下方使用扫码或手机号验证码登录，完成后点「完成绑定」"
            : "请点页面右上角「登录」，使用 QQ / 微信扫码或账号登录后点「完成绑定」");
        statusText.setTextColor(Studio.SECOND);
        statusText.setTextSize(12);
        statusText.setPadding((int) (14 * d), (int) (6 * d), (int) (14 * d), (int) (6 * d));
        statusText.setBackgroundColor(0xff101420);
        root.addView(statusText);

        webView = new WebView(this);
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        applyUa();

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request == null || request.getUrl() == null) return true;
                String scheme = request.getUrl().getScheme();
                // 仅允许 https/http 在 WebView 内加载，拦截外链拉起其他 App 的危险跳转
                return !"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme);
            }

            @Override public void onPageFinished(WebView view, String url) {
                String found = extractTargetCookie();
                if (!found.isEmpty()) {
                    statusText.setText("已检测到登录态，点右上角「完成绑定」即可生效");
                    statusText.setTextColor(Studio.GREEN);
                }
            }
        });

        root.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        webView.loadUrl(startUrl());
        handler.postDelayed(probeCookie, 1500);
    }

    private Button navBtn(String label, int color) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(color);
        b.setTextSize(13);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        return b;
    }

    private void applyUa() {
        WebSettings s = webView.getSettings();
        if (desktopMode) s.setUserAgentString(DESKTOP_UA);
        else s.setUserAgentString(null);
    }

    private String startUrl() {
        if (platform == OnlineTrack.Platform.NETEASE) {
            return desktopMode ? "https://music.163.com/#/login" : "https://y.music.163.com/m/";
        }
        return desktopMode ? "https://y.qq.com/" : "https://i.y.qq.com/n2/m/index.html";
    }

    private static boolean hasCookieKey(String raw, String key) {
        if (raw == null || raw.isEmpty()) return false;
        for (String part : raw.split(";")) {
            String trimmed = part.trim();
            String prefix = key + "=";
            if (trimmed.startsWith(prefix)) {
                return trimmed.length() > prefix.length();
            }
        }
        return false;
    }

    private String extractTargetCookie() {
        CookieManager cm = CookieManager.getInstance();
        if (platform == OnlineTrack.Platform.NETEASE) {
            String raw = cm.getCookie("https://music.163.com/");
            if (hasCookieKey(raw, "MUSIC_U")) {
                return PlaylistLink.cookie(raw);
            }
            return "";
        }
        for (String origin : new String[]{"https://y.qq.com/", "https://u.y.qq.com/"}) {
            String raw = cm.getCookie(origin);
            if (hasCookieKey(raw, "qqmusic_key") || hasCookieKey(raw, "qm_keyst")) {
                return QqMusic.normalizeCookie(raw);
            }
        }
        return "";
    }

    private void tryComplete() {
        String cookie = extractTargetCookie();
        if (cookie.isEmpty()) {
            Toast.makeText(this, "尚未检测到登录 Cookie，请先完成登录再点击", Toast.LENGTH_SHORT).show();
            return;
        }
        AuthManager am = AuthManager.get(this);
        if (platform == OnlineTrack.Platform.NETEASE) {
            statusText.setText("正在验证网易云账号…");
            Files.worker.execute(() -> {
                String nick = null;
                try { nick = Netease.verifyAccount(cookie); } catch (Exception ignored) {}
                final String fNick = nick;
                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    am.save(OnlineTrack.Platform.NETEASE, cookie, fNick == null ? "" : fNick, fNick != null, persist);
                    finishWithOk(fNick == null ? "网易云账号已绑定" : "已绑定网易云：" + fNick);
                });
            });
        } else {
            String uin = QqMusic.extractUin(cookie);
            String nick = "0".equals(uin) ? "" : "QQ " + uin;
            am.save(OnlineTrack.Platform.QQ, cookie, nick, !"0".equals(uin), persist);
            finishWithOk("0".equals(uin) ? "QQ 音乐凭证已绑定" : "已绑定 " + nick);
        }
    }

    private void finishWithOk(String msg) {
        finished = true;
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        Intent res = new Intent().putExtra(EXTRA_PLATFORM, platform.name());
        setResult(RESULT_OK, res);
        finish();
    }

    @Override protected void onDestroy() {
        finished = true;
        handler.removeCallbacksAndMessages(null);
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                (android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) parent.removeView(webView);
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
