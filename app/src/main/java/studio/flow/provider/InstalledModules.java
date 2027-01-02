package studio.flow.provider;

/** Compile-time extension point. Existing providers stay on their legacy path during migration. */
public final class InstalledModules {
    private InstalledModules() {}
    public static PlatformRegistry create() {
        return new PlatformRegistry();
    }
}
