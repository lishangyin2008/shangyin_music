package studio.flow.provider;

import java.util.EnumMap;
import java.util.Objects;
import studio.flow.provider.PlatformModule.Id;

/** Immutable after construction. An absent capability must not be offered by the UI. */
public final class PlatformRegistry {
    private final EnumMap<Id,PlatformModule> modules = new EnumMap<>(Id.class);

    public PlatformRegistry(PlatformModule... installed) {
        for(PlatformModule module : installed) {
            Id id=Objects.requireNonNull(module.id());
            if(modules.put(id,module)!=null) throw new IllegalArgumentException("duplicate "+id);
        }
    }

    public <T extends PlatformModule> T find(Id id,Class<T> capability) {
        PlatformModule module=modules.get(id);
        return capability.isInstance(module) ? capability.cast(module) : null;
    }
}
