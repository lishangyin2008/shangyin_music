package studio.flow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.flow.provider.ArtistInfo
import studio.flow.provider.OnlineTrack
import studio.flow.provider.RemotePlaylist
import java.time.LocalDate
import java.time.YearMonth

/** 资料库：6 项筛选（全部 / 喜欢 / 歌单 / 本地 / 离线 / 设备导出）。 */
@Composable
fun LibraryScreen(
    state: AppState,
    actions: AppActions,
    topPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val lib = state.libRef
    val tabs = listOf("全部", "喜欢", "歌单", "本地", "离线", "设备导出")

    Column(modifier = Modifier.fillMaxSize().padding(top = topPadding.calculateTopPadding())) {
        TopHeaderBar(
            title = "资料库",
            state = state,
            extraActionIcon = Icons.Rounded.Add,
            extraActionDesc = "新建或导入",
            onExtraAction = { state.showImportHub = true },
            onSearch = onOpenSearch,
            onSettings = onOpenSettings,
        )

        // 分段胶囊筛选
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(tabs) { idx, title ->
                val active = state.libraryFilter == idx
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) state.accentColor().copy(alpha = 0.24f) else Color(0x18FFFFFF))
                        .border(0.7.dp, if (active) state.accentColor().copy(alpha = 0.55f) else Color(0x20FFFFFF), CircleShape)
                        .clickable { state.libraryFilter = idx }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = title,
                        color = if (active) state.accentColor() else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (lib == null) return@Column

        when (state.libraryFilter) {
            2 -> PlaylistsSubView(state = state, lib = lib, actions = actions)
            4 -> OfflineSubView(state = state, lib = lib, actions = actions)
            5 -> DeviceExportSubView(state = state, lib = lib, actions = actions)
            else -> {
                val filterArg = when (state.libraryFilter) {
                    1 -> 1 // liked
                    3 -> 3 // local
                    else -> 0 // all
                }
                val ids = remember(state.libRevision, filterArg) { lib.shown("", filterArg) }
                LazyColumn(
                    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 166.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(ids, key = { it }) { songIdx ->
                        val s = lib.songs[songIdx]
                        SongListRow(
                            state = state,
                            songIndex = songIdx,
                            song = s,
                            isCurrent = songIdx == state.currentSongIndex,
                            onClick = { actions.onPlaySong(songIdx, ids) },
                            onLike = { actions.onToggleLike(songIdx) },
                            onMore = {
                                state.pendingPickSongIdx = songIdx
                                state.showPickPlaylist = true
                            },
                        )
                    }
                    if (ids.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(42.dp), contentAlignment = Alignment.Center) {
                                Text("暂无曲目，点右上角「+」导入音频或歌单", color = TextSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsSubView(state: AppState, lib: Library, actions: AppActions) {
    val platformFilters = listOf("全部", "本机", "网易云", "QQ 音乐")
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 166.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                platformFilters.forEachIndexed { i, label ->
                    val active = state.playlistPlatform == i
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) Color(0x28FFFFFF) else Color(0x10FFFFFF))
                            .clickable { actions.onSetPlaylistPlatform(i) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (active) TextPrimary else TextTertiary, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.Refresh, "刷新外部歌单", tint = state.accentColor(),
                    modifier = Modifier.size(30.dp).padding(5.dp).clickable { actions.onRefreshExternalPlaylists() },
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillActionButton("＋ 新建歌单", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onCreatePlaylist() }, Modifier.weight(1f))
                PillActionButton("链接导入", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onOpenPlaylistDownload() }, Modifier.weight(1f))
            }
        }
        if (state.extPlaylistStatus.isNotBlank()) {
            item { Text(state.extPlaylistStatus, color = TextSecondary, fontSize = 12.sp) }
        }

        // 本机歌单
        if (state.playlistPlatform == 0 || state.playlistPlatform == 1) {
            item { PlaylistGroupHeader("本机歌单", lib.playlists.size, (state.foldedPlaylists and 1) != 0) { actions.onToggleFold(0) } }
            if ((state.foldedPlaylists and 1) == 0) {
                items(lib.playlists, key = { "lp:${it.id}" }) { pl ->
                    val coverIdx = pl.songIds.firstOrNull { it in lib.songs.indices } ?: -1
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp), alphaTop = 0.14f, alphaBot = 0.08f,
                        modifier = Modifier.fillMaxWidth().clickable {
                            state.activeLocalPlaylistId = pl.id
                            state.showLocalPlaylist = true
                        },
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverArtImage(state, coverIdx, cornerRadius = 10.dp, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text("本机 · ${pl.songIds.size} 首", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            if (state.bookmarks.isNotEmpty()) {
                item { PlaylistGroupHeader("收藏的外部歌单", state.bookmarks.size, (state.foldedPlaylists and 32) != 0) { actions.onToggleFold(5) } }
                if ((state.foldedPlaylists and 32) == 0) {
                    items(state.bookmarks, key = { "bm:${it.platform}:${it.id}" }) { rp ->
                        RemotePlaylistRow(state, rp) { actions.onOpenExternalPlaylist(rp) }
                    }
                }
            }
        }

        // 网易云
        if (state.playlistPlatform == 0 || state.playlistPlatform == 2) {
            if (state.neteaseCreated.isNotEmpty()) {
                item { PlaylistGroupHeader("网易云 · 我创建", state.neteaseCreated.size, (state.foldedPlaylists and 2) != 0) { actions.onToggleFold(1) } }
                if ((state.foldedPlaylists and 2) == 0) {
                    items(state.neteaseCreated, key = { "nc:${it.id}" }) { rp ->
                        RemotePlaylistRow(state, rp) { actions.onOpenExternalPlaylist(rp) }
                    }
                }
            }
            if (state.neteaseSubscribed.isNotEmpty()) {
                item { PlaylistGroupHeader("网易云 · 我收藏", state.neteaseSubscribed.size, (state.foldedPlaylists and 4) != 0) { actions.onToggleFold(2) } }
                if ((state.foldedPlaylists and 4) == 0) {
                    items(state.neteaseSubscribed, key = { "ns:${it.id}" }) { rp ->
                        RemotePlaylistRow(state, rp) { actions.onOpenExternalPlaylist(rp) }
                    }
                }
            }
        }

        // QQ 音乐
        if (state.playlistPlatform == 0 || state.playlistPlatform == 3) {
            if (state.qqPlaylists.isNotEmpty()) {
                item { PlaylistGroupHeader("QQ 音乐 · 我创建", state.qqPlaylists.size, (state.foldedPlaylists and 8) != 0) { actions.onToggleFold(3) } }
                if ((state.foldedPlaylists and 8) == 0) {
                    items(state.qqPlaylists, key = { "qp:${it.id}" }) { rp ->
                        RemotePlaylistRow(state, rp) { actions.onOpenExternalPlaylist(rp) }
                    }
                }
            }
            if (state.qqSubscribed.isNotEmpty()) {
                item { PlaylistGroupHeader("QQ 音乐 · 我收藏", state.qqSubscribed.size, (state.foldedPlaylists and 16) != 0) { actions.onToggleFold(4) } }
                if ((state.foldedPlaylists and 16) == 0) {
                    items(state.qqSubscribed, key = { "qs:${it.id}" }) { rp ->
                        RemotePlaylistRow(state, rp) { actions.onOpenExternalPlaylist(rp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistGroupHeader(title: String, count: Int, folded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$title ($count)", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(if (folded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess, null, tint = TextTertiary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RemotePlaylistRow(state: AppState, rp: RemotePlaylist, onClick: () -> Unit) {
    GlassSurface(
        shape = RoundedCornerShape(16.dp), alphaTop = 0.14f, alphaBot = 0.08f,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverArtImage(state, -1, url = rp.coverUrl ?: "", cornerRadius = 10.dp, modifier = Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(rp.name, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${rp.badge()} · ${rp.trackCount} 首", color = TextSecondary, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
private fun OfflineSubView(state: AppState, lib: Library, actions: AppActions) {
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 166.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                "已离线缓存 ${state.offlineIds.size} 首 · 共 ${state.offlineCacheText}",
                color = TextSecondary, fontSize = 12.5.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        items(state.offlineIds, key = { it }) { songIdx ->
            val s = lib.songs.getOrNull(songIdx) ?: return@items
            SongListRow(
                state = state,
                songIndex = songIdx,
                song = s,
                isCurrent = songIdx == state.currentSongIndex,
                trailingText = state.offlineSizes[songIdx] ?: "",
                onClick = { actions.onPlaySong(songIdx, state.offlineIds.toList()) },
                onMore = { actions.onRemoveOffline(songIdx) },
            )
        }
    }
}

@Composable
private fun DeviceExportSubView(state: AppState, lib: Library, actions: AppActions) {
    val exportable = remember(state.libRevision) { lib.shown("", 4) }
    Column(modifier = Modifier.fillMaxSize()) {
        GlassSurface(
            shape = RoundedCornerShape(18.dp), alphaTop = 0.18f, alphaBot = 0.10f,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Usb, null, tint = state.accentColor(), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("外接播放器 MP3 导出", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("已选 ${state.exportSelected.size} / ${exportable.size} 首", color = TextSecondary, fontSize = 11.5.sp)
                }
                Text(
                    if (state.exportSelected.size == exportable.size && exportable.isNotEmpty()) "取消全选" else "全选",
                    color = state.accentColor(), fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        if (state.exportSelected.size == exportable.size) state.exportSelected.clear()
                        else { state.exportSelected.clear(); state.exportSelected.addAll(exportable) }
                    }.padding(horizontal = 6.dp),
                )
            }
        }
        Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            PillActionButton("导出已选 MP3 至设备", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onExportSelectedMp3() }, Modifier.fillMaxWidth())
        }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 166.dp), modifier = Modifier.weight(1f)) {
            items(exportable, key = { it }) { songIdx ->
                val s = lib.songs[songIdx]
                val checked = songIdx in state.exportSelected
                Row(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (checked) state.exportSelected.remove(songIdx) else state.exportSelected.add(songIdx)
                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        null, tint = if (checked) state.accentColor() else TextTertiary,
                        modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** 顶部搜索图标唤起的全屏液态玻璃搜索页（同步搜索本地 + 网易云 + QQ 音乐 + 歌手聚合）。 */
@Composable
fun SearchOverlay(state: AppState, actions: AppActions) {
    val lib = state.libRef
    val localMatches = remember(state.libRevision, state.searchQuery, state.searchSourceMask) {
        if (lib == null || state.searchSourceMask == Library.NETEASE || state.searchSourceMask == Library.QQ) emptyList()
        else if (state.searchQuery.isBlank()) emptyList()
        else lib.shown(state.searchQuery, 0)
    }
    val shownOnline = state.onlineResults.filter {
        state.searchSourceMask != Library.LOCAL && (state.searchSourceMask == 0 || (it.origins and state.searchSourceMask) != 0)
    }
    val shownArtists = state.artistResults.filter {
        state.searchSourceMask != Library.LOCAL && (state.searchSourceMask == 0 || (it.origins and state.searchSourceMask) != 0)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BlurredArtworkBackdrop(state = state)
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassSurface(
                    shape = CircleShape, alphaTop = 0.28f, alphaBot = 0.18f,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = TextSecondary, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (state.searchQuery.isEmpty()) {
                                Text("搜索歌曲、专辑、歌手（本地 / 网易云 / QQ）", color = TextTertiary, fontSize = 13.5.sp, maxLines = 1)
                            }
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = {
                                    state.searchQuery = it
                                    actions.onSearchQueryChanged(it)
                                },
                                singleLine = true,
                                textStyle = TextStyle(color = TextPrimary, fontSize = 14.5.sp),
                                cursorBrush = SolidColor(state.accentColor()),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { actions.onSearchSubmit(state.searchQuery) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.searchQuery.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close, "清空", tint = TextSecondary,
                                modifier = Modifier.size(19.dp).clickable { actions.onClearSearch() },
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    "取消", color = state.accentColor(), fontSize = 14.5.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { state.showSearch = false }.padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }

            // 来源筛选
            val sources = listOf(0 to "全部", Library.LOCAL to "本地", Library.NETEASE to "网易云", Library.QQ to "QQ 音乐")
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sources.forEach { (mask, label) ->
                    val active = state.searchSourceMask == mask
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) state.accentColor().copy(alpha = 0.24f) else Color(0x14FFFFFF))
                            .clickable { state.searchSourceMask = mask }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(label, color = if (active) state.accentColor() else TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            if (state.onlineStatus.isNotBlank()) {
                Text(state.onlineStatus, color = TextTertiary, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            }

            LazyColumn(
                contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
                modifier = Modifier.weight(1f),
            ) {
                // 双平台聚合歌手横向条
                if (shownArtists.isNotEmpty()) {
                    item {
                        Text("歌手", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(shownArtists) { art ->
                                GlassSurface(
                                    shape = RoundedCornerShape(18.dp), alphaTop = 0.20f, alphaBot = 0.12f,
                                    modifier = Modifier.width(172.dp).clickable { actions.onOpenArtist(art) },
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (art.avatarUrl.isNotBlank()) {
                                            CoverArtImage(state, -1, url = art.avatarUrl, cornerRadius = 24.dp, modifier = Modifier.size(44.dp).clip(CircleShape))
                                        } else {
                                            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.Person, null, tint = TextSecondary)
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(art.name, color = TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(art.sourceLabel(), color = TextTertiary, fontSize = 10.5.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }

                if (localMatches.isNotEmpty() && lib != null) {
                    item {
                        Text("本机曲库", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                    }
                    items(localMatches, key = { "loc:$it" }) { idx ->
                        val s = lib.songs[idx]
                        SongListRow(
                            state = state,
                            songIndex = idx,
                            song = s,
                            isCurrent = idx == state.currentSongIndex,
                            onClick = { actions.onPlaySong(idx, localMatches); state.showSearch = false },
                            onLike = { actions.onToggleLike(idx) },
                        )
                    }
                }

                if (shownOnline.isNotEmpty()) {
                    item {
                        Text("双平台在线结果（已合并去重）", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                    }
                    itemsIndexed(shownOnline, key = { idx, t -> "${t.neteaseId}:${t.qqMid}:$idx" }) { _, track ->
                        OnlineTrackRow(
                            state = state,
                            track = track,
                            onPlay = { actions.onPlayOnlineTrack(track, null, false) },
                            onQuickAdd = { actions.onQuickSaveOnline(track) },
                            onMore = { actions.onPlayOnlineTrack(track, null, true) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineTrackRow(
    state: AppState,
    track: OnlineTrack,
    onPlay: () -> Unit,
    onQuickAdd: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(state, -1, url = track.coverUrl ?: "", cornerRadius = 10.dp, modifier = Modifier.size(46.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${track.artist}  ·  ${track.sourceLabel()}", color = TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.Add, "快速收藏", tint = state.accentColor(), modifier = Modifier.size(34.dp).padding(7.dp).clickable(onClick = onQuickAdd))
        Icon(Icons.Rounded.MoreHoriz, "更多", tint = TextSecondary, modifier = Modifier.size(34.dp).padding(7.dp).clickable(onClick = onMore))
    }
}

/** 跨平台合并歌手详情页（可切换介绍优先级 + 双平台合并歌曲列表）。 */
@Composable
fun ArtistSheet(state: AppState, actions: AppActions) {
    val art = state.activeArtist ?: return
    val (bio, bioSource) = art.resolveBio(state.artistBioPriority)
    ModalGlassSheet(
        title = art.name.ifBlank { "歌手详情" },
        subtitle = art.sourceLabel(),
        onDismiss = { state.showArtist = false },
    ) {
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverArtImage(state, -1, url = art.avatarUrl, cornerRadius = 38.dp, modifier = Modifier.size(72.dp).clip(CircleShape))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(art.name, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(art.summaryLine(), color = TextSecondary, fontSize = 12.sp)
                    }
                    PillActionButton(
                        text = "播放全部",
                        primary = true,
                        accent = state.accentColor(),
                        onAccent = state.onAccentColor(),
                        reduceMotion = state.reduceMotion,
                        onClick = { actions.onPlayArtistAll(art) },
                    )
                }
            }
            item {
                GlassSurface(shape = RoundedCornerShape(18.dp), alphaTop = 0.14f, alphaBot = 0.08f) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (bioSource.isNotBlank()) "简介 · 来源：$bioSource" else "简介",
                                color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "优先级：${Prefs.artistBioLabel(state.artistBioPriority)}",
                                color = state.accentColor(), fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { actions.onCycleBioPriority() }.padding(4.dp),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val displayBio = when {
                            state.artistLoading && bio.isBlank() -> "正在同步双平台歌手介绍与曲目…"
                            bio.isBlank() -> "当前平台暂未提供该歌手介绍"
                            else -> bio
                        }
                        Text(
                            text = displayBio,
                            color = TextPrimary.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = if (state.artistBioExpanded) 40 else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { state.artistBioExpanded = !state.artistBioExpanded },
                        )
                    }
                }
            }
            itemsIndexed(art.tracks, key = { i, t -> "${t.neteaseId}:${t.qqMid}:$i" }) { _, track ->
                OnlineTrackRow(
                    state = state,
                    track = track,
                    onPlay = { actions.onPlayOnlineTrack(track, null, false) },
                    onQuickAdd = { actions.onQuickSaveOnline(track) },
                    onMore = { actions.onPlayOnlineTrack(track, null, true) },
                )
            }
        }
    }
}

/** 分组化苹果风格设置面板。 */
@Composable
fun SettingsSheet(state: AppState, actions: AppActions) {
    val backdropLabels = listOf("放大模糊封面", "真实色系渐变", "极简纯黑")
    ModalGlassSheet(
        title = "设置与账号",
        subtitle = "ShangyinMusic 0.13.0 · 路线 B (Compose + Media3)",
        onDismiss = { state.showSettings = false },
    ) {
        LazyColumn(contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                SettingsGroupCard("外观与动态背景") {
                    SettingsRowItem(
                        title = "强调色",
                        value = Theme.accentLabel(state.accentMode),
                        valueColor = state.accentColor(),
                        onClick = { actions.onSetAccentMode((state.accentMode + 1) % 3) },
                    )
                    SettingsRowItem(
                        title = "播放与主页背景",
                        value = backdropLabels.getOrElse(state.backdropMode) { backdropLabels[0] },
                        subtitle = "纯黑封面严格提取中性深灰，不按歌名随机变色",
                        valueColor = state.accentColor(),
                        onClick = { actions.onSetBackdropMode((state.backdropMode + 1) % 3) },
                    )
                    SettingsRowItem("定制主页模块", value = "${state.homeModules.size} 个显示中", onClick = {
                        state.showSettings = false
                        state.showHomeEditor = true
                    })
                    SettingsRowItem("减弱动效", trailing = {
                        LiquidSwitch(state.reduceMotion, state.accentColor(), { actions.onSetReduceMotion(!state.reduceMotion) })
                    })
                    SettingsRowItem("齿轮触觉反馈", showDivider = false, trailing = {
                        LiquidSwitch(state.hapticsEnabled, state.accentColor(), { actions.onSetHaptics(!state.hapticsEnabled) })
                    })
                }
            }
            item {
                SettingsGroupCard("账号与双平台同步") {
                    SettingsRowItem("网易云音乐", value = state.neteaseBadge, onClick = { actions.onOpenAccounts() })
                    SettingsRowItem("QQ 音乐", value = state.qqBadge, onClick = { actions.onOpenAccounts() })
                    SettingsRowItem("自动同步外部歌单", showDivider = false, trailing = {
                        LiquidSwitch(state.autoSyncPlaylists, state.accentColor(), { actions.onSetAutoSync(!state.autoSyncPlaylists) })
                    })
                }
            }
            item {
                SettingsGroupCard("音源与播放偏好") {
                    SettingsRowItem("全局音源顺序", value = Prefs.sourceOrderLabel(state.globalSourceOrder), onClick = { actions.onCycleSourceOrder() })
                    SettingsRowItem("歌手介绍优先级", value = Prefs.artistBioLabel(state.artistBioPriority), onClick = { actions.onCycleBioPriority() })
                    SettingsRowItem("点歌直接播放", trailing = {
                        LiquidSwitch(state.directPlay, state.accentColor(), { actions.onSetDirectPlay(!state.directPlay) })
                    })
                    SettingsRowItem("听感与 AutoEq 均衡器", value = state.effectsInfo, onClick = { state.showSettings = false; state.showSound = true })
                    SettingsRowItem("默认下载音质 / 格式", value = "${state.defaultQualityLabel} · ${state.defaultFormatLabel}", showDivider = false, onClick = { actions.onOpenPlaylistDownload() })
                }
            }
            item {
                SettingsGroupCard("歌词与沉浸") {
                    SettingsRowItem("显示双语翻译", trailing = {
                        LiquidSwitch(state.lyricTranslation, state.accentColor(), { actions.onSetTranslation(!state.lyricTranslation) })
                    })
                    SettingsRowItem("自动沉浸延迟", value = if (state.lyricDelayMs > 0) "${state.lyricDelayMs / 1000f} 秒" else "关闭", onClick = { actions.onCycleLyricDelay() })
                    SettingsRowItem("歌词字号", value = listOf("小", "标准", "大", "特大").getOrElse(state.lyricFontStep) { "标准" }, onClick = { actions.onCycleLyricFontStep() })
                    SettingsRowItem("本曲时间校准", value = "${if (state.lyricOffsetMs > 0) "+" else ""}${state.lyricOffsetMs} ms", showDivider = false, onClick = {
                        actions.onAdjustLyricOffset(if (state.lyricOffsetMs >= 500) -state.lyricOffsetMs else 200)
                    })
                }
            }
            item {
                SettingsGroupCard("数据与维护") {
                    SettingsRowItem("资料库状态", value = state.backupStatusText)
                    SettingsRowItem("撤销最近一次曲目合并", value = "${state.mergeUndoCount} 条可撤销", onClick = { actions.onUndoMerge() })
                    SettingsRowItem("导出备份 (JSON v2)", onClick = { actions.onBackupExport() })
                    SettingsRowItem("导入并合并备份", onClick = { actions.onBackupImport() })
                    SettingsRowItem("清理临时缓存", value = state.cacheSizeText, onClick = { actions.onClearCache() })
                    SettingsRowItem("清空播放历史", value = "${state.historyCount} 条", onClick = { actions.onClearHistory() })
                    SettingsRowItem("检查 GitHub 更新", onClick = { actions.onCheckUpdates() })
                    SettingsRowItem("验证安装包签名", showDivider = false, onClick = { actions.onVerifyApk() })
                }
            }
            item {
                Text(
                    text = "引擎：${state.engineLabel} · 离线音频上限 ${if (state.storageLimitBytes > 0) "${state.storageLimitBytes / 1073741824} GB" else "不限"}",
                    color = TextTertiary, fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
    }
}

/** 听感、10 段 EQ、AutoEq、Headroom、交叉馈送与旁路面板。 */
@Composable
fun SoundSheet(state: AppState, actions: AppActions) {
    @Suppress("UNUSED_EXPRESSION")
    state.soundVersion
    val p = state.soundProfile
    ModalGlassSheet(
        title = "听感与均衡器",
        subtitle = "${state.outputRoute} · ${state.effectsInfo}",
        onDismiss = { state.showSound = false },
        headerAction = {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (p.bypass) state.accentColor() else Color(0x22FFFFFF))
                    .clickable { SoundPanel.apply(p, "audioBypass", 0); actions.onSoundChanged() }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(if (p.bypass) "已旁路" else "旁路", color = if (p.bypass) state.onAccentColor() else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SegmentedPill(
                    options = SoundProfile.NAMES.toList(),
                    selectedIndex = if (!p.bypass && p.preset in 0..3) p.preset else 0,
                    accent = state.accentColor(),
                    reduceMotion = state.reduceMotion,
                    onSelect = { SoundPanel.apply(p, "preset", it); actions.onSoundChanged() },
                )
            }
            item {
                GlassSurface(shape = RoundedCornerShape(20.dp), alphaTop = 0.14f, alphaBot = 0.08f) {
                    Column(Modifier.padding(14.dp)) {
                        for (i in 0 until 10) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(SoundProfile.LABEL[i], color = TextSecondary, fontSize = 11.5.sp, modifier = Modifier.width(34.dp))
                                Slider(
                                    value = (p.gains[i] + 10) / 20f,
                                    onValueChange = {
                                        p.gains[i] = Math.round(it * 20f - 10f).coerceIn(-10, 10)
                                        p.preset = -1; p.eq = true; p.bypass = false
                                        actions.onSoundChanged()
                                    },
                                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = state.accentColor()),
                                    modifier = Modifier.weight(1f).height(26.dp),
                                )
                                Text("${if (p.gains[i] > 0) "+" else ""}${p.gains[i]}", color = state.accentColor(), fontSize = 11.sp, modifier = Modifier.width(30.dp))
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillActionButton(
                        if (p.peqFilters.isEmpty()) "导入 AutoEq (.txt)" else "清除 AutoEq",
                        false, state.accentColor(), state.onAccentColor(), state.reduceMotion,
                        { if (p.peqFilters.isEmpty()) actions.onImportAutoEq() else actions.onClearAutoEq() },
                        Modifier.weight(1.4f),
                    )
                    PillActionButton(
                        "重置 EQ", false, state.accentColor(), state.onAccentColor(), state.reduceMotion,
                        { SoundPanel.apply(p, "audioReset", 0); actions.onSoundChanged() },
                        Modifier.weight(1f),
                    )
                }
            }
            item {
                SettingsGroupCard("声场与过渡") {
                    SettingsRowItem("交叉馈送 (Crossfeed)", value = if (p.crossfeed == 0) "关闭" else "${p.crossfeed}%", trailing = {
                        Slider(
                            value = p.crossfeed / 100f,
                            onValueChange = { p.crossfeed = Math.round(it * 100f).coerceIn(0, 100); actions.onSoundChanged() },
                            modifier = Modifier.width(150.dp),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = state.accentColor()),
                        )
                    })
                    SettingsRowItem("交叉淡化", value = "${p.crossfade} 秒", trailing = {
                        Slider(
                            value = p.crossfade / 12f,
                            onValueChange = { p.crossfade = Overlap.seconds(Math.round(it * 12f)); actions.onSoundChanged() },
                            modifier = Modifier.width(150.dp),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = state.accentColor()),
                        )
                    })
                    SettingsRowItem("防削波余量 (Headroom)", trailing = {
                        LiquidSwitch(p.headroom, state.accentColor(), { SoundPanel.apply(p, "audioHeadroom", 0); actions.onSoundChanged() })
                    })
                    SettingsRowItem("动态音量均衡", trailing = {
                        LiquidSwitch(p.autoLevel, state.accentColor(), { SoundPanel.apply(p, "audioLevel", 0); actions.onSoundChanged() })
                    })
                    SettingsRowItem("下一首预载", trailing = {
                        LiquidSwitch(p.gapless, state.accentColor(), { SoundPanel.apply(p, "audioGap", 0); actions.onSoundChanged() })
                    })
                    SettingsRowItem("切歌淡入", trailing = {
                        LiquidSwitch(p.fade, state.accentColor(), { SoundPanel.apply(p, "audioFade", 0); actions.onSoundChanged() })
                    })
                    SettingsRowItem("USB 原样输出请求", value = if (state.usbEnabled) "已请求" else "关闭", showDivider = false, onClick = { actions.onToggleUsb() })
                }
            }
            item {
                Text("注：经系统音频会话处理，未实测设备不宣称 bit-perfect。", color = TextTertiary, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

/** G1 真实状态下载与离线缓存队列面板。 */
@Composable
fun DownloadsSheet(state: AppState, actions: AppActions) {
    val tasks = state.downloadTasks
    val queued = tasks.count { it.state == DownloadQueue.QUEUED }
    val running = tasks.count { it.state == DownloadQueue.RUNNING }
    val paused = tasks.count { it.state == DownloadQueue.PAUSED }
    val done = tasks.count { it.state == DownloadQueue.DONE }
    val failed = tasks.count { it.state == DownloadQueue.FAILED }
    val cancelled = tasks.count { it.state == DownloadQueue.CANCELLED }

    ModalGlassSheet(
        title = "下载与缓存队列",
        subtitle = "排队 $queued · 进行 $running · 暂停 $paused · 完成 $done · 失败 $failed · 取消 $cancelled",
        onDismiss = { state.showDownloads = false },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillActionButton(
                    if (state.downloadRunning) (if (state.downloadPaused) "继续" else "暂停") else "继续队列",
                    true, state.accentColor(), state.onAccentColor(), state.reduceMotion,
                    { actions.onPauseDownload() }, Modifier.weight(1f),
                )
                PillActionButton("重试失败", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onRetryAllDownloads() }, Modifier.weight(1f))
                PillActionButton("清理完成", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onClearDoneDownloads() }, Modifier.weight(1f))
            }
            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                if (tasks.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            Text("当前没有下载或离线缓存任务", color = TextSecondary, fontSize = 13.sp)
                        }
                    }
                }
                items(tasks, key = { it.id }) { task ->
                    GlassSurface(shape = RoundedCornerShape(16.dp), alphaTop = 0.14f, alphaBot = 0.08f) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(task.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sub = buildString {
                                        append(task.artist.ifBlank { "在线音频" })
                                        if (task.message.isNotBlank()) append(" · ").append(task.message)
                                    }
                                    Text(sub, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = if (task.state == DownloadQueue.DONE) "移除记录" else task.stateLabel(),
                                    color = when (task.state) {
                                        DownloadQueue.FAILED -> DangerRed
                                        DownloadQueue.DONE -> SuccessMint
                                        else -> state.accentColor()
                                    },
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { actions.onDownloadTaskAction(task.id) }.padding(6.dp),
                                )
                            }
                            if (task.state == DownloadQueue.RUNNING && task.progress > 0) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                                    color = state.accentColor(),
                                    trackColor = Color(0x28FFFFFF),
                                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QueueSheet(state: AppState, actions: AppActions) {
    val lib = state.libRef ?: return
    val queue = remember(state.libRevision) { lib.queue.toList() }
    ModalGlassSheet(title = "播放队列", subtitle = "共 ${queue.size} 首", onDismiss = { state.showQueue = false }) {
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            items(queue, key = { "q:$it" }) { idx ->
                val s = lib.songs.getOrNull(idx) ?: return@items
                SongListRow(
                    state = state, songIndex = idx, song = s, isCurrent = idx == state.currentSongIndex,
                    onClick = { actions.onPlaySong(idx, null); state.showQueue = false },
                )
            }
        }
    }
}

@Composable
fun QualityMenuSheet(state: AppState, actions: AppActions) {
    val options = listOf(1 to "极高 HD · 320 kbps", 2 to "无损 FLAC · CD 音质", 3 to "Hi-Res · 母带级优先")
    ModalGlassSheet(title = "切换播放音质", subtitle = "当前：${state.qualityDetails}", onDismiss = { state.showQuality = false }) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { (tier, label) ->
                val active = state.preferredTier == tier
                GlassSurface(
                    shape = RoundedCornerShape(18.dp), alphaTop = if (active) 0.30f else 0.14f, alphaBot = 0.08f,
                    modifier = Modifier.fillMaxWidth().clickable { state.showQuality = false; actions.onChangeTier(tier) },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = if (active) state.accentColor() else TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (active) Text("当前偏好", color = state.accentColor(), fontSize = 12.sp)
                    }
                }
            }
            Text("实际播放音质受平台版权、会员及网络环境影响，不可用时自动向下平滑回退。", color = TextTertiary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        }
    }
}

@Composable
fun CalendarSheet(state: AppState) {
    @Suppress("UNUSED_EXPRESSION")
    state.listeningRevision
    val today = remember { LocalDate.now() }
    val ym = remember { YearMonth.from(today) }
    val firstDay = ym.atDay(1)
    val indent = firstDay.dayOfWeek.value - 1
    val days = ym.lengthOfMonth()
    val ramp = listOf(Color(0x12FFFFFF), Color(0xFF224044), Color(0xFF2A6161), Color(0xFF408C83), Color(0xFF68BCAA), Color(0xFFA9F1D9))

    ModalGlassSheet(title = "听歌日历", subtitle = "${ym.year} 年 ${ym.monthValue} 月", onDismiss = { state.showCalendar = false }) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            GlassSurface(shape = RoundedCornerShape(20.dp), alphaTop = 0.18f, alphaBot = 0.10f) {
                Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatCol("今天", Listening.time(state.listeningRef.day(today)))
                    StatCol("本周", Listening.time(state.listeningRef.range(today.minusDays((today.dayOfWeek.value - 1).toLong()), today)))
                    StatCol("本月", Listening.time(state.listeningRef.range(firstDay, today)))
                }
            }
            val weekDays = listOf("一", "二", "三", "四", "五", "六", "日")
            Row(Modifier.fillMaxWidth()) {
                weekDays.forEach { d ->
                    Text(d, color = TextTertiary, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            val totalCells = indent + days
            val rows = (totalCells + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until 7) {
                            val num = r * 7 + c - indent + 1
                            if (num < 1 || num > days) {
                                Spacer(Modifier.weight(1f).height(38.dp))
                            } else {
                                val d = ym.atDay(num)
                                val lvl = Listening.shade(state.listeningRef.day(d))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ramp[lvl.coerceIn(0, 5)])
                                        .border(if (d == today) 1.4.dp else 0.dp, if (d == today) state.accentColor() else Color.Transparent, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("$num", color = if (lvl > 2) Color(0xFF0C1B1B) else TextPrimary, fontSize = 12.5.sp, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ImportHubSheet(state: AppState, actions: AppActions) {
    ModalGlassSheet(title = "导入与快捷操作", onDismiss = { state.showImportHub = false }) {
        LazyColumn(contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                SettingsGroupCard("音频与歌单") {
                    SettingsRowItem("导入本机音频文件", onClick = { state.showImportHub = false; actions.onOpenImportAudio() })
                    SettingsRowItem("粘贴歌单链接导入 / 下载", onClick = { state.showImportHub = false; actions.onOpenPlaylistDownload() })
                    SettingsRowItem("导入网易云 CSV 清单", onClick = { state.showImportHub = false; actions.onOpenCsv(true) })
                    SettingsRowItem("导入 QQ 音乐 CSV 清单", onClick = { state.showImportHub = false; actions.onOpenCsv(false) })
                    SettingsRowItem("新建本机歌单", showDivider = false, onClick = { state.showImportHub = false; actions.onCreatePlaylist() })
                }
            }
            item {
                SettingsGroupCard("账号与工具") {
                    SettingsRowItem("绑定网易云 / QQ 账号", onClick = { state.showImportHub = false; actions.onOpenAccounts() })
                    SettingsRowItem("刷新外部歌单", onClick = { state.showImportHub = false; actions.onRefreshExternalPlaylists() })
                    SettingsRowItem("打开下载与缓存队列", onClick = { state.showImportHub = false; state.showDownloads = true })
                    SettingsRowItem("听歌日历", showDivider = false, onClick = { state.showImportHub = false; state.showCalendar = true })
                }
            }
        }
    }
}

@Composable
fun ExtPlaylistSheet(state: AppState, actions: AppActions) {
    @Suppress("UNUSED_EXPRESSION")
    state.activeExtRevision
    val rp = state.activeExtPlaylist ?: return
    val isBookmarked = state.bookmarks.any { it.platform == rp.platform && it.id == rp.id }

    ModalGlassSheet(
        title = rp.name,
        subtitle = "${rp.badge()} · ${rp.tracks.size} / ${maxOf(rp.trackCount, rp.tracks.size)} 首",
        onDismiss = { state.showExtPlaylist = false },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { PillActionButton("播放全部", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onPlayExternalAll(rp) }) }
                item { PillActionButton(if (isBookmarked) "已收藏" else "收藏歌单", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onBookmarkExternalPlaylist(rp) }) }
                item { PillActionButton("存为快照", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onSaveRemoteSnapshot(rp) }) }
                item { PillActionButton(if (state.fusionSelecting) "退出勾选(${state.fusionCount})" else "跨单融合", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onToggleFusionMode() }) }
                if (rp.platform == OnlineTrack.Platform.NETEASE) {
                    item { PillActionButton("批量下载", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onDownloadExternalPlaylist(rp) }) }
                }
            }
            if (state.fusionSelecting) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillActionButton("全选已加载", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onPickLoadedFusion() }, Modifier.weight(1f))
                    PillActionButton("整合预览 (${state.fusionCount})", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onReviewFusion() }, Modifier.weight(1.2f))
                }
            }
            if (state.extTracksLoading) {
                LinearProgressIndicator(color = state.accentColor(), modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(2.5.dp))
            }
            if (state.extRetry) {
                Box(Modifier.padding(18.dp)) {
                    PillActionButton("加载中断，点此重试", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onRefreshExternalTracks(rp) }, Modifier.fillMaxWidth())
                }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(rp.tracks, key = { i, t -> "${t.neteaseId}:${t.qqMid}:$i" }) { _, track ->
                    if (state.fusionSelecting) {
                        val picked = state.fusionContains?.invoke(track) == true
                        Row(
                            Modifier.fillMaxWidth().clickable { actions.onToggleFusionTrack(track) }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (picked) state.accentColor() else TextTertiary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = TextSecondary, fontSize = 11.5.sp, maxLines = 1)
                            }
                        }
                    } else {
                        OnlineTrackRow(
                            state = state, track = track,
                            onPlay = { actions.onPlayOnlineTrack(track, rp, false) },
                            onQuickAdd = { actions.onQuickSaveOnline(track) },
                            onMore = { actions.onPlayOnlineTrack(track, rp, true) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LocalPlaylistSheet(state: AppState, actions: AppActions) {
    val lib = state.libRef ?: return
    val pl = lib.findPlaylist(state.activeLocalPlaylistId) ?: return
    val songs = pl.songIds.filter { it in lib.songs.indices }

    ModalGlassSheet(title = pl.name, subtitle = "本机歌单 · ${songs.size} 首", onDismiss = { state.showLocalPlaylist = false }) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { PillActionButton("播放全部", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { if (songs.isNotEmpty()) { actions.onPlaySong(songs[0], songs); state.showLocalPlaylist = false } }) }
                item { PillActionButton("整合 / 写回", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onSyncLocalPlaylist(pl.id) }) }
                item { PillActionButton("重命名", false, state.accentColor(), state.onAccentColor(), state.reduceMotion, { actions.onRenamePlaylist(pl.id) }) }
                item { PillActionButton("删除", false, DangerRed, Color.White, state.reduceMotion, { actions.onDeletePlaylist(pl.id) }) }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(songs, key = { "lpRow:$it" }) { songIdx ->
                    val s = lib.songs[songIdx]
                    SongListRow(
                        state = state, songIndex = songIdx, song = s, isCurrent = songIdx == state.currentSongIndex,
                        onClick = { actions.onPlaySong(songIdx, songs); state.showLocalPlaylist = false },
                        onMore = { actions.onToggleSongInPlaylist(pl.id, songIdx) },
                    )
                }
            }
        }
    }
}

@Composable
fun PickPlaylistSheet(state: AppState, actions: AppActions) {
    val lib = state.libRef ?: return
    val songIdx = state.pendingPickSongIdx
    val song = lib.songs.getOrNull(songIdx)
    ModalGlassSheet(title = "加入歌单", subtitle = song?.name, onDismiss = { state.showPickPlaylist = false }) {
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                PillActionButton("＋ 新建本机歌单", true, state.accentColor(), state.onAccentColor(), state.reduceMotion, { state.showPickPlaylist = false; actions.onCreatePlaylist() }, Modifier.fillMaxWidth())
            }
            items(lib.playlists, key = { it.id }) { pl ->
                val contains = songIdx in pl.songIds
                GlassSurface(
                    shape = RoundedCornerShape(16.dp), alphaTop = 0.14f, alphaBot = 0.08f,
                    modifier = Modifier.fillMaxWidth().clickable {
                        actions.onToggleSongInPlaylist(pl.id, songIdx)
                        state.showPickPlaylist = false
                    },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pl.name, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("${pl.songIds.size} 首", color = TextSecondary, fontSize = 11.5.sp)
                        }
                        if (contains) Text("已在歌单", color = state.accentColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun OnlineActionSheet(state: AppState, actions: AppActions) {
    val track = state.pendingOnlineTrack ?: return
    ModalGlassSheet(title = track.title, subtitle = "${track.artist} · ${track.sourceLabel()}", onDismiss = { state.showOnlineAction = false }) {
        LazyColumn(contentPadding = PaddingValues(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SettingsGroupCard {
                    SettingsRowItem("立即播放", onClick = { state.showOnlineAction = false; actions.onPlayOnlineTrack(track, null, false) })
                    SettingsRowItem("查看歌手详情（双平台合并）", onClick = { state.showOnlineAction = false; actions.onOpenArtistByName(track.artist, track.origins) })
                    SettingsRowItem("喜欢这首歌", onClick = { state.showOnlineAction = false; actions.onLikeOnlineTrack(track) })
                    SettingsRowItem("加入本机歌单", onClick = { state.showOnlineAction = false; actions.onQuickSaveOnline(track) })
                    SettingsRowItem("下载缓存到离线", showDivider = false, onClick = { state.showOnlineAction = false; actions.onCacheOnlineTrack(track) })
                }
            }
            item {
                SettingsGroupCard("此曲音源偏好") {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "自动", Library.LOCAL to "本地", Library.NETEASE to "网易云", Library.QQ to "QQ").forEach { (pref, lbl) ->
                            Box(
                                Modifier.weight(1f).clip(CircleShape).background(Color(0x22FFFFFF))
                                    .clickable { actions.onSetOnlineSourcePref(track, pref) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lbl, color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
