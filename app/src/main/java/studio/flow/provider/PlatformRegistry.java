package studio.flow.provider;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import studio.flow.provider.PlatformModule.AccountProfileReader;
import studio.flow.provider.PlatformModule.DetailedAccount;
import studio.flow.provider.PlatformModule.Favorites;
import studio.flow.provider.PlatformModule.GrantedPlayback;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Library;
import studio.flow.provider.PlatformModule.Lyrics;
import studio.flow.provider.PlatformModule.PagedLibrary;
import studio.flow.provider.PlatformModule.PagedSearch;
import studio.flow.provider.PlatformModule.Playback;
import studio.flow.provider.PlatformModule.Qr;
import studio.flow.provider.PlatformModule.Search;
import studio.flow.provider.PlatformModule.Sms;

/** Immutable after construction. An absent capability must not be offered by the UI. */
public final class PlatformRegistry {
    private final EnumMap<Id,PlatformModule> modules = new EnumMap<>(Id.class);

    public PlatformRegistry(PlatformModule... installed) {
        for(PlatformModule module : installed) {
            if (module == null) throw new IllegalArgumentException("null module");
            Id id=Objects.requireNonNull(module.id());
            if(modules.put(id,module)!=null) throw new IllegalArgumentException("duplicate "+id);
        }
    }

    public <T extends PlatformModule> T find(Id id,Class<T> capability) {
        PlatformModule module=modules.get(id);
        return capability.isInstance(module) ? capability.cast(module) : null;
    }

    public boolean hasCapability(Id id, Class<? extends PlatformModule> capability) {
        return find(id, capability) != null;
    }

    public List<Id> installedIds() {
        return Collections.unmodifiableList(new ArrayList<>(modules.keySet()));
    }

    public List<PlatformModule> modules() {
        return Collections.unmodifiableList(new ArrayList<>(modules.values()));
    }

    /** 返回模块实际声明的能力键集合，供宿主界面按真实能力决定入口显隐。 */
    public Set<String> capabilitiesOf(Id id) {
        PlatformModule module = modules.get(id);
        if (module == null) return Collections.emptySet();
        LinkedHashSet<String> caps = new LinkedHashSet<>();
        if (module instanceof Search) caps.add("search");
        if (module instanceof PagedSearch) caps.add("paged_search");
        if (module instanceof Library) caps.add("library");
        if (module instanceof PagedLibrary) caps.add("paged_library");
        if (module instanceof Qr) caps.add("qr");
        if (module instanceof Sms) caps.add("sms");
        if (module instanceof DetailedAccount) caps.add("detailed_account");
        if (module instanceof AccountProfileReader) caps.add("profile");
        if (module instanceof Favorites) caps.add("favorites");
        if (module instanceof Lyrics) caps.add("lyrics");
        if (module instanceof Playback) caps.add("playback");
        if (module instanceof GrantedPlayback) caps.add("granted_playback");
        return Collections.unmodifiableSet(caps);
    }
}
