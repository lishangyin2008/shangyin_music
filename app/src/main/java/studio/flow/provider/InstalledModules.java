package studio.flow.provider;

import java.util.EnumMap;
import studio.flow.provider.PlatformModule.Id;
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

    /**
     * 供宿主注入经官方授权配置的平台模块；未显式传入的酷狗/汽水继续回退为 unconfigured() 占位，
     * 确保缺失授权时不暴露任何假入口或未授权能力。
     */
    public static PlatformRegistry create(PlatformModule... authorized) {
        EnumMap<Id, PlatformModule> map = new EnumMap<>(Id.class);
        map.put(Id.KUGOU, KugouModule.unconfigured());
        map.put(Id.QISHUI, QishuiModule.unconfigured());
        if (authorized != null) {
            for (PlatformModule module : authorized) {
                if (module == null) continue;
                map.put(module.id(), module);
            }
        }
        return new PlatformRegistry(map.values().toArray(new PlatformModule[0]));
    }
}
