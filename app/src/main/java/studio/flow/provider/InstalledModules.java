package studio.flow.provider;

import studio.flow.provider.kugou.KugouModule;
import studio.flow.provider.qishui.QishuiModule;

/** Compile-time extension point. Existing providers stay on their legacy path during migration. */
public final class InstalledModules {
    private InstalledModules() {}
    public static PlatformRegistry create() {
        // 默认注册未授权占位实例：仅声明平台身份，不暴露未获授权的登录、曲库或播放能力。
        return new PlatformRegistry(
                KugouModule.unconfigured(),
                QishuiModule.unconfigured()
        );
    }
}
