package studio.flow

import android.graphics.Bitmap
import android.os.Build
import studio.flow.provider.ArtistInfo
import studio.flow.provider.OnlineTrack
import studio.flow.provider.RemotePlaylist
import java.util.Collections

/**
 * 将现有 Main.java 全部业务能力无损桥接到 Route B Compose AppState / AppActions。
 * 所有业务逻辑仍走 Main / Playback / Library / Prefs / DownloadService，杜绝双份实现漂移。
 */
internal object MainComposeAdapter {

    private var lastListDigest: Int = 0
    private var lastCoverKey: String = ""
    private var lastCoverIdentity: Int = 0

    @JvmStatic
    fun resolveSongBitmap(host: Main, songIdx: Int, large: Boolean): Bitmap? {
        val lib = host.lib ?: return null
        val media = host.media ?: return null
        if (songIdx !in lib.songs.indices) return null
        val song = lib.songs[songIdx]
        if (song.demo()) {
            return media.demoCover(song.art)
        }
        val local = Files.art.get(song)
        if (local != null && !local.isRecycled) return local
        val url = song.coverUrl
        if (!url.isNullOrBlank()) {
            val net = CoverLoader.peekOrLoad(url, large)
            if (net != null && !net.isRecycled) {
                if (!large) Files.art.put(song, net)
                return net
            }
        }
        CoverLoader.requestSongCover(song)
        return null
    }

    @JvmStatic
    fun resolveUrlBitmap(url: String, large: Boolean): Bitmap? {
        if (url.isBlank()) return null
        val bmp = CoverLoader.peekOrLoad(url, large)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    @JvmStatic
    fun syncTick(host: Main, state: AppState) {
        val media = host.media ?: return
        val lib = host.lib ?: return
        val ui = host.ui ?: return
        state.isPlaying = media.isPlaying
        state.isBuffering = media.buffering
        state.positionMs = media.pos()
        state.durationMs = media.duration()
        state.playMode = lib.mode
        state.sourceLabel = media.activeSourceLabel
        state.qualityDetails = media.actualDetails
        state.actualTier = media.actualTier
        state.preferredTier = lib.prefer
        state.effectsInfo = media.rack.info
        state.outputRoute = AudioRack.route(media.player)

        val idx = lib.current
        val song = lib.now()
        val coverBmp = resolveSongBitmap(host, idx, true)
        val cKey = "${song.uid}:${song.coverUrl}"
        val cId = System.identityHashCode(coverBmp)
        if (idx != state.currentSongIndex || cKey != lastCoverKey || cId != lastCoverIdentity || lib.revision != state.libRevision) {
            lastCoverKey = cKey
            lastCoverIdentity = cId
            syncFull(host, state)
        }
    }

    @JvmStatic
    fun syncFull(host: Main, state: AppState) {
        val media = host.media ?: return
        val lib = host.lib ?: return
        val ui = host.ui ?: return
        val p = Prefs.get(host)

        state.libRef = lib
        state.listeningRef = media.log.data
        state.listeningRevision = media.log.data.revision

        val idx = lib.current
        val song = lib.now()
        state.currentSongIndex = idx
        state.currentTitle = song.name
        state.currentArtist = song.artist
        state.currentAlbum = song.album
        state.currentLiked = song.liked
        state.currentLocal = song.demo() || song.files.isNotEmpty()
        state.currentCached = StreamCache.get(song) != null
        state.currentCaching = media.downloads.busy(song)
        state.currentAlbumSaved = ui.albums.contains(CollectionView.key(song))
        state.isPlaying = media.isPlaying
        state.isBuffering = media.buffering
        state.positionMs = media.pos()
        state.durationMs = media.duration()
        state.playMode = lib.mode
        state.sourceLabel = media.activeSourceLabel
        state.qualityDetails = media.actualDetails
        state.actualTier = media.actualTier
        state.preferredTier = lib.prefer
        state.effectsInfo = media.rack.info
        state.outputRoute = AudioRack.route(media.player)
        state.usbEnabled = media.usb.enabled
        state.storageLimitBytes = ui.limit

        // 真实封面像素与感知取色（纯黑封面严格返回中性深灰，零歌名哈希假紫色！）
        val coverBmp = resolveSongBitmap(host, idx, true)
        state.currentCoverBitmap = coverBmp
        state.currentPalette = CoverPaletteCache.get(song.uid.ifBlank { song.name }, coverBmp)

        // 偏好与账户状态
        state.backdropMode = p.backdropMode
        state.accentMode = p.accentMode
        state.reduceMotion = ui.sound.reduceMotion
        state.hapticsEnabled = p.hapticsEnabled
        state.autoSyncPlaylists = p.autoSyncPlaylists
        state.globalSourceOrder = p.globalSourceOrder
        state.artistBioPriority = p.artistBioPriority
        state.directPlay = ui.directPlay
        state.lyricTranslation = ui.translation
        state.lyricDelayMs = ui.lyricDelay
        state.lyricFontStep = ui.fontStep
        state.lyricOffsetMs = ui.lyricOffset
        state.defaultQualityLabel = ui.defaultQualityLabel
        state.defaultFormatLabel = ui.defaultFormatLabel
        state.cacheSizeText = ui.cacheSizeText
        state.offlineCacheText = ui.offlineCacheText
        state.neteaseBadge = ui.neteaseBadge
        state.qqBadge = ui.qqBadge
        state.neteaseBound = ui.neteaseBound
        state.qqBound = ui.qqBound
        state.accountActive = ui.accountActive
        state.mergeUndoCount = lib.mergeHistory.size
        state.historyCount = lib.history.size
        state.backupStatusText = ui.backupStatusText
        state.downloadRunning = ui.downloadRunning
        state.downloadPaused = ui.downloadPaused
        state.extPlaylistStatus = ui.extPlaylistStatus
        state.playlistPlatform = ui.playlistPlatform
        state.foldedPlaylists = ui.foldedPlaylists
        state.quickFolderName = ui.folder()?.name ?: Studio.QUICK_NAME
        state.setHomeModulesFromCsv(p.homeModules)

        // 歌词
        state.lyricsSheet = media.activeLyrics
        state.lyricsLoading = media.lyricsLoading
        state.lyricsIsGuide = media.guide

        // 音效
        state.soundProfile = ui.sound
        state.soundVersion++

        // 搜索与歌手
        state.onlineStatus = ui.onlineStatus
        state.extLoading = ui.extLoading
        state.extTracksLoading = ui.extTracksLoading
        state.extRetry = ui.extRetry
        state.activeExtPlaylist = ui.activeExtPlaylist
        state.activeExtRevision++
        state.activeLocalPlaylistId = ui.activePlaylistId
        state.pendingOnlineTrack = ui.pendingOnlineTrack
        state.activeArtist = ui.activeArtist
        state.artistLoading = ui.artistLoading
        state.artistBioExpanded = ui.artistBioExpanded
        state.fusionSelecting = ui.fusion.selecting
        state.fusionCount = ui.fusion.size()

        // 集合快照：仅在内容变化时批量更新避免不必要的 Compose 列表抖动
        val dlSnap = p.downloadQueue.snapshot()
        val digest = computeDigest(ui, dlSnap)
        if (digest != lastListDigest || lib.revision != state.libRevision) {
            lastListDigest = digest
            replaceList(state.onlineResults, ui.onlineResults)
            replaceList(state.artistResults, ui.artistResults)
            replaceList(state.neteaseCreated, ui.neteaseCreated)
            replaceList(state.neteaseSubscribed, ui.neteaseSubscribed)
            replaceList(state.qqPlaylists, ui.qqPlaylists)
            replaceList(state.qqSubscribed, ui.qqSubscribed)
            replaceList(state.bookmarks, ui.bookmarks.items)
            replaceList(state.feed, ui.feed)
            replaceList(state.downloadTasks, dlSnap)
            replaceList(state.offlineIds, ui.offlineIds)
            state.offlineSizes.clear()
            state.offlineSizes.putAll(ui.sizes)
            replaceList(state.savedAlbumKeys, ui.albums.toList())
        }

        // 确保在 Media3 架构说明上诚实标注当前运行引擎
        state.engineLabel = "Media3 封装就绪 · Playback 兼容运行 (API ${Build.VERSION.SDK_INT})"

        // 始终递增 libRevision，使封面懒加载完成与资料库变化都能立即触发重组
        state.libRevision = lib.revision + (CoverLoader.tone(song).toLong() and 1L) * 0L
        if (state.libRevision != lib.revision) state.libRevision = lib.revision
        // 用独立版本戳强制刷新封面格子（零性能损耗）
        if (host.coverTick > 0L) state.libRevision = lib.revision + host.coverTick * 100_000L
    }

    private fun computeDigest(ui: Studio, dl: List<DownloadQueue.Task>): Int {
        var h = ui.onlineResults.size * 31 + ui.artistResults.size
        h = h * 31 + ui.neteaseCreated.size * 7 + ui.neteaseSubscribed.size * 13
        h = h * 31 + ui.qqPlaylists.size * 17 + ui.qqSubscribed.size * 19
        h = h * 31 + ui.bookmarks.items.size * 23 + ui.feed.size * 29
        h = h * 31 + ui.offlineIds.size * 37 + ui.albums.size * 41
        for (t in dl) h = h * 31 + t.id.hashCode() + t.state * 7 + t.progress * 3 + t.message.hashCode()
        for (rp in ui.feed) h = h * 31 + rp.coverUrl.hashCode() + rp.name.hashCode()
        for (rp in ui.neteaseCreated) h = h * 31 + rp.coverUrl.hashCode() + rp.trackCount
        for (rp in ui.qqPlaylists) h = h * 31 + rp.coverUrl.hashCode() + rp.trackCount
        if (ui.onlineResults.isNotEmpty()) h = h * 31 + ui.onlineResults[0].title.hashCode()
        if (ui.artistResults.isNotEmpty()) h = h * 31 + ui.artistResults[0].name.hashCode()
        return h
    }

    private fun <T> replaceList(target: MutableList<T>, src: List<T>) {
        target.clear()
        target.addAll(src)
    }

    @JvmStatic
    fun createActions(host: Main, state: AppState): AppActions = object : AppActions {
        override fun onPlaySong(index: Int, queue: List<Int>?) {
            val lib = host.lib ?: return
            if (index !in lib.songs.indices) return
            if (queue != null && queue.isNotEmpty()) {
                host.openQueue(index, queue)
            } else {
                host.media?.play(index)
            }
            host.refreshUi()
        }

        override fun onTogglePlay() { host.act("toggle") }
        override fun onNext() { host.act("next") }
        override fun onPrev() { host.act("prev") }
        override fun onSeek(ms: Int) { host.media?.seek(ms); host.refreshUi() }
        override fun onToggleLike(index: Int) { host.act("like:$index") }
        override fun onCycleMode() { host.act("mode") }
        override fun onChangeTier(tier: Int) { host.act("tier:$tier") }
        override fun onCacheCurrent() { host.act("cacheCurrent") }
        override fun onToggleSaveAlbum() {
            val media = host.media ?: return
            val lib = host.lib ?: return
            val ui = host.ui ?: return
            val key = CollectionView.key(lib.now())
            if (ui.albums.contains(key)) {
                ui.albums.remove(key)
                host.notice("已从唱片架移出")
            } else {
                ui.albums.add(key)
                host.notice("已摆上唱片架")
            }
            media.rack.sp.edit().putStringSet("albums", HashSet(ui.albums)).apply()
            host.refreshUi()
        }
        override fun onRemoveAlbumKey(songIndex: Int) {
            host.act("unAlbum:$songIndex")
        }
        override fun onImportLyrics() { host.act("importLyrics") }
        override fun onOpenImportAudio() { host.act("audio") }
        override fun onOpenPlaylistDownload() { host.act("playlist") }
        override fun onOpenCsv(isNetease: Boolean) { host.act(if (isNetease) "netease" else "qq") }
        override fun onCreatePlaylist() { host.act("newPlaylist") }
        override fun onRenamePlaylist(id: String) {
            host.ui?.activePlaylistId = id
            host.act("renamePlaylist")
        }
        override fun onDeletePlaylist(id: String) {
            host.ui?.activePlaylistId = id
            host.act("deletePlaylist")
        }
        override fun onSyncLocalPlaylist(id: String) {
            host.ui?.activePlaylistId = id
            host.syncLocalPlaylist()
        }
        override fun onToggleSongInPlaylist(playlistId: String, songIndex: Int) {
            val lib = host.lib ?: return
            val tp = lib.findPlaylist(playlistId) ?: return
            val added = lib.toggleInPlaylist(playlistId, songIndex)
            host.media?.store()
            host.notice(if (added) "已加入「${tp.name}」" else "已从「${tp.name}」移除")
            host.refreshUi()
        }
        override fun onOpenExternalPlaylist(rp: RemotePlaylist) {
            val ui = host.ui ?: return
            if (host.media?.offline() == true) { host.notice("仅本地模式已开启"); return }
            ui.activeExtPlaylist = rp
            ui.extRetry = false
            state.activeExtPlaylist = rp
            state.showExtPlaylist = true
            host.loadTracks(rp)
            host.refreshUi()
        }
        override fun onRefreshExternalPlaylists() { host.act("refreshExtPl") }
        override fun onRotateFeed() { host.act("rotateFeed") }
        override fun onBookmarkExternalPlaylist(rp: RemotePlaylist) {
            host.ui?.activeExtPlaylist = rp
            host.act("bookmark")
        }
        override fun onRefreshExternalTracks(rp: RemotePlaylist) {
            host.loadTracks(rp)
            host.refreshUi()
        }
        override fun onSaveRemoteSnapshot(rp: RemotePlaylist) {
            host.ui?.activeExtPlaylist = rp
            host.act("saveRemote")
        }
        override fun onDownloadExternalPlaylist(rp: RemotePlaylist) {
            host.ui?.activeExtPlaylist = rp
            host.act("extDownload")
        }
        override fun onPlayExternalAll(rp: RemotePlaylist) {
            host.ui?.activeExtPlaylist = rp
            host.act("extPlayAll")
            if (rp.tracks.isNotEmpty()) {
                state.showExtPlaylist = false
                state.playerExpanded = true
            }
        }
        override fun onToggleFusionMode() { host.act("selectMode") }
        override fun onToggleFusionTrack(track: OnlineTrack) {
            val ui = host.ui ?: return
            if (PlaylistMix.key(track).isEmpty()) host.notice("缺少曲目标识，已跳过")
            else ui.fusion.toggle(track)
            host.refreshUi()
        }
        override fun onPickLoadedFusion() { host.act("pickLoaded") }
        override fun onReviewFusion() { host.act("reviewMix") }
        override fun onClearFusion() { host.act("clearMix") }
        override fun onPlayOnlineTrack(track: OnlineTrack, origin: RemotePlaylist?, forceMenu: Boolean) {
            host.chooseTrack(track, origin, forceMenu)
            if (!forceMenu && host.ui?.directPlay == true) {
                state.showSearch = false
                state.showExtPlaylist = false
                state.showArtist = false
                state.playerExpanded = true
            }
            host.refreshUi()
        }
        override fun onQuickSaveOnline(track: OnlineTrack) {
            host.quickSave(track, false)
            host.refreshUi()
        }
        override fun onCacheOnlineTrack(track: OnlineTrack) {
            host.ui?.pendingOnlineTrack = track
            host.act("oaCache")
        }
        override fun onLikeOnlineTrack(track: OnlineTrack) {
            host.ui?.pendingOnlineTrack = track
            host.act("oaLike")
        }
        override fun onSetOnlineSourcePref(track: OnlineTrack, pref: Int) {
            host.ui?.pendingOnlineTrack = track
            host.act("oaSrc:$pref")
        }
        override fun onSearchQueryChanged(query: String) {
            host.ui?.query = query
            host.scheduleOnlineSearch()
        }
        override fun onSearchSubmit(query: String) {
            host.ui?.query = query
            host.runOnlineSearch()
        }
        override fun onOpenArtist(artist: ArtistInfo) {
            host.openArtistPage(artist)
            state.showArtist = true
            host.refreshUi()
        }
        override fun onOpenArtistByName(rawName: String, origins: Int) {
            val primary = rawName.trim().split(Regex("[/,、&×]")).firstOrNull()?.trim() ?: ""
            if (primary.isEmpty()) { host.notice("缺少歌手信息"); return }
            host.openArtistPage(ArtistInfo(primary, "", 0, "", origins))
            state.showArtist = true
            host.refreshUi()
        }
        override fun onPlayArtistAll(artist: ArtistInfo) {
            host.ui?.activeArtist = artist
            host.act("artistPlayAll")
            state.showArtist = false
            state.playerExpanded = true
        }
        override fun onOpenAccounts() { host.act("accounts") }
        override fun onSetAccentMode(mode: Int) { host.act("accent:$mode") }
        override fun onSetBackdropMode(mode: Int) {
            val p = Prefs.get(host)
            p.backdropMode = mode.coerceIn(0, 2)
            p.save()
            state.backdropMode = p.backdropMode
            host.notice("背景模式：" + listOf("放大模糊封面", "真实色系渐变", "极简纯黑")[p.backdropMode])
            host.refreshUi()
        }
        override fun onSetReduceMotion(on: Boolean) {
            val ui = host.ui ?: return
            ui.sound.reduceMotion = on
            host.media?.soundChanged()
            host.refreshUi()
        }
        override fun onSetHaptics(on: Boolean) { host.act("toggleHaptics") }
        override fun onSetAutoSync(on: Boolean) { host.act("toggleAutoSync") }
        override fun onCycleSourceOrder() { host.act("cycleSourceOrder") }
        override fun onCycleBioPriority() { host.act("cycleBioPriority") }
        override fun onCycleLyricDelay() { host.act("delay") }
        override fun onCycleLyricFontStep() { host.act("fontSize") }
        override fun onAdjustLyricOffset(deltaMs: Int) {
            if (deltaMs == 0) host.act("offset:0")
            else host.act("offset:${deltaMs / 100}")
        }
        override fun onCycleStorageLimit() { host.act("cacheLimit") }
        override fun onToggleUsb() { host.act("usb") }
        override fun onSetDirectPlay(on: Boolean) { host.act("direct") }
        override fun onSetTranslation(on: Boolean) { host.act("translation") }
        override fun onClearCache() { host.act("clearCache") }
        override fun onClearHistory() { host.act("clearHistory") }
        override fun onUndoMerge() { host.act("undoMerge") }
        override fun onBackupExport() { host.act("backupExport") }
        override fun onBackupImport() { host.act("backupImport") }
        override fun onCheckUpdates() { host.act("updates") }
        override fun onVerifyApk() { host.act("verifyApp") }
        override fun onSoundChanged() {
            host.media?.soundChanged()
            state.soundVersion++
            host.refreshUi()
        }
        override fun onImportAutoEq() { host.act("importAutoEq") }
        override fun onClearAutoEq() { host.act("clearAutoEq") }
        override fun onPauseDownload() { host.act("pauseDownload") }
        override fun onCancelDownload() { host.act("cancelDownload") }
        override fun onRetryAllDownloads() { host.act("dlRetryAll") }
        override fun onClearDoneDownloads() { host.act("dlClearDone") }
        override fun onDownloadTaskAction(taskId: String) { host.act("dlTask:$taskId") }
        override fun onRemoveOffline(songIndex: Int) { host.act("removeOffline:$songIndex") }
        override fun onExportSelectedMp3() {
            val ui = host.ui ?: return
            ui.selected.clear()
            ui.selected.addAll(state.exportSelected)
            host.act("transfer")
        }
        override fun onSaveHomeModules(csv: String) {
            val p = Prefs.get(host)
            p.homeModules = csv
            p.save()
        }
        override fun onPickFolder() { host.act("folder") }
        override fun onClearSearch() {
            host.clearSearch()
            state.searchQuery = ""
            state.onlineResults.clear()
            state.artistResults.clear()
            state.onlineStatus = ""
            host.refreshUi()
        }
        override fun onRemoveQueueSong(songIndex: Int) {
            val lib = host.lib ?: return
            lib.queue.remove(Integer.valueOf(songIndex))
            host.media?.queueChanged()
            host.refreshUi()
        }
        override fun onToggleFold(bit: Int) { host.act("plFold:$bit") }
        override fun onSetPlaylistPlatform(value: Int) { host.act("plPlatform:$value") }
        override fun onShuffleAll() {
            val lib = host.lib ?: return
            lib.setQueue(lib.shown("", 0))
            lib.mode = 2
            host.media?.next(1)
            host.refreshUi()
        }
    }
}
