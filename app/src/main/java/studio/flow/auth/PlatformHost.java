package studio.flow.auth;

import android.content.Context;
import java.io.IOException;
import java.util.Set;
import studio.flow.provider.InstalledModules;
import studio.flow.provider.PlatformModule;
import studio.flow.provider.PlatformModule.Account;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformRegistry;

/**
 * 新平台模块（酷狗 / 汽水）与 Android 宿主间的轻量桥接器。
 *
 * - 默认通过 {@link InstalledModules#create()} 仅注册 unconfigured() 占位，严禁以模拟数据冒充可登录平台。
 * - 当宿主取得官方授权网关配置后，可结合 {@link #sessionStore()} 构造真实模块并调用 {@link #configureAuthorized}。
 * - 与既有网易云 / QQ 的 {@link AuthManager} 完全隔离，不改动现有播放、歌词、调音与界面路径。
 */
public final class PlatformHost {
    private static PlatformHost INSTANCE;

    private final AndroidPlatformSessionStore sessionStore;
    private volatile PlatformRegistry registry;
    private long revision;

    private PlatformHost(Context context) {
        this.sessionStore = new AndroidPlatformSessionStore(context);
        this.registry = InstalledModules.create();
    }

    public static synchronized PlatformHost get(Context context) {
        if (INSTANCE == null) {
            if (context == null) throw new IllegalArgumentException("missing context");
            INSTANCE = new PlatformHost(context.getApplicationContext());
        }
        return INSTANCE;
    }

    public AndroidPlatformSessionStore sessionStore() {
        return sessionStore;
    }

    public PlatformRegistry registry() {
        return registry;
    }

    public synchronized long revision() {
        return revision;
    }

    /** 按官方授权模块重建不可变注册表，并在能力变更时递增修订号以驱动宿主清理旧会话缓存。 */
    public synchronized void configureAuthorized(PlatformModule... authorized) {
        PlatformRegistry next = InstalledModules.create(authorized);
        for (Id id : new Id[]{Id.KUGOU, Id.QISHUI}) {
            if (next.capabilitiesOf(id).isEmpty()) {
                sessionStore.clear(id);
            }
        }
        this.registry = next;
        this.revision++;
    }

    public Set<String> capabilities(Id id) {
        return registry.capabilitiesOf(id);
    }

    public boolean hasAnyCapability(Id id) {
        return !registry.capabilitiesOf(id).isEmpty();
    }

    /** 返回真实能力状态文案，避免向界面虚报可用登录。 */
    public String statusSummary(Id id) {
        PlatformModule mod = registry.find(id, PlatformModule.class);
        if (mod == null) return "未安装";
        if (registry.capabilitiesOf(id).isEmpty()) return "待官方授权接入";
        Account acc = registry.find(id, Account.class);
        if (acc == null) return "已启用公开能力";
        try {
            String name = acc.accountName();
            return (name == null || name.isEmpty()) ? "未登录" : ("已登录：" + name);
        } catch (IOException e) {
            return "状态暂不可用";
        }
    }

    /** 退出指定平台账号：销毁内存会话、清除 Keystore 密文并递增修订号。 */
    public synchronized void logoutAndClear(Id id) {
        if (id == null) return;
        Account acc = registry.find(id, Account.class);
        if (acc != null) {
            try {
                acc.logout();
            } catch (IOException ignored) {
            }
        }
        sessionStore.clear(id);
        revision++;
    }
}
