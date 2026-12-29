package studio.flow

import android.graphics.Bitmap
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import studio.flow.provider.ArtistInfo
import studio.flow.provider.OnlineTrack
import studio.flow.provider.RemotePlaylist

/** 可自由拆卸、排序的主页模块定义。 */
data class HomeModuleMeta(val id: String, val title: String, val subtitle: String)

val ALL_HOME_MODULES: List<HomeModuleMeta> = listOf(
    HomeModuleMeta("hero_deck", "焦点叠卡", "大图轮播与封面动态光晕"),
    HomeModuleMeta("continue_listen", "接着听", "最近播放快捷三格"),
    HomeModuleMeta("vinyl_shelf", "我的唱片架", "封套侧脊快速入口"),
    HomeModuleMeta("recommend", "为你推荐", "双平台同步推荐歌单"),
    HomeModuleMeta("calendar", "今日听歌日历", "21 天听歌热力图"),
)

const val DEFAULT_HOME_MODULES = "hero_deck,continue_listen,vinyl_shelf,recommend,calendar"

/** 路线 B Compose UI 统一响应式状态容器，由 Main.java 双向同步现有业务层。 */
@Stable
class AppState {
    // 导航与页面状态：底部仅 3 个核心页（首页 / 专辑架 / 资料库），搜索收进顶部图标
    var selectedTab by mutableIntStateOf(0) // 0=首页, 1=专辑架, 2=资料库
    var playerExpanded by mutableStateOf(false)
    var artworkMode by mutableIntStateOf(0)
    var playerMode by mutableIntStateOf(0) // 0=封面, 1=独立黑胶唱片, 2=歌词
    var libraryFilter by mutableIntStateOf(2) // 2 is the profile root, 6 is listening history
    var playlistKind by mutableIntStateOf(0) // all, created, saved
    var libraryQuery by mutableStateOf("")
    var playlistPlatform by mutableIntStateOf(0) // 0=全部,1=本机,2=网易云,3=QQ
    var foldedPlaylists by mutableIntStateOf(0)

    // 浮层/面板
    var showSearch by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var showHomeEditor by mutableStateOf(false)
    var showQueue by mutableStateOf(false)
    var showSound by mutableStateOf(false)
    var showDownloads by mutableStateOf(false)
    var showQuality by mutableStateOf(false)
    var showArtist by mutableStateOf(false)
    var showCalendar by mutableStateOf(false)
    var showImportHub by mutableStateOf(false)
    var showExtPlaylist by mutableStateOf(false)
    var showLocalPlaylist by mutableStateOf(false)
    var showPickPlaylist by mutableStateOf(false)
    var showOnlineAction by mutableStateOf(false)
    var focusedAlbum by mutableStateOf("")
    var shelfGridMode by mutableStateOf(false)

    // 播放核心状态
    var currentSongIndex by mutableIntStateOf(0)
    var currentTitle by mutableStateOf("海风来信")
    var currentArtist by mutableStateOf("Shangyin Studio")
    var currentAlbum by mutableStateOf("Shangyin 原声")
    var currentLiked by mutableStateOf(false)
    var currentCached by mutableStateOf(false)
    var currentLocal by mutableStateOf(true)
    var currentCaching by mutableStateOf(false)
    var currentAlbumSaved by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(false)
    var positionMs by mutableIntStateOf(0)
    var durationMs by mutableIntStateOf(32_000)
    var playMode by mutableIntStateOf(0) // 0=顺序 1=单曲 2=随机
    var sourceLabel by mutableStateOf("内置试听")
    var qualityDetails by mutableStateOf("MP3 · 48 kHz · 320 kbps")
    var actualTier by mutableIntStateOf(1)
    var preferredTier by mutableIntStateOf(1)
    var outputRoute by mutableStateOf("等待音频输出")
    var effectsInfo by mutableStateOf("原声直通 · 未经处理")
    var engineLabel by mutableStateOf("Media3 架构就绪")
    var usbEnabled by mutableStateOf(false)
    var storageLimitBytes by mutableLongStateOf(0L)

    // 真实封面像素与主题（零歌名哈希假紫色！）
    var currentCoverBitmap by mutableStateOf<Bitmap?>(null)
    var currentPalette by mutableStateOf(CoverPaletteCache.NEUTRAL)
    var backdropMode by mutableIntStateOf(0) // 0=放大模糊封面 1=封面真实色系渐变 2=极简纯黑
    var accentMode by mutableIntStateOf(Theme.ACCENT_COVER) // 0=跟随封面 1=珊瑚红 2=极简银白
    var reduceMotion by mutableStateOf(false)
    var hapticsEnabled by mutableStateOf(true)
    var autoSyncPlaylists by mutableStateOf(true)
    var globalSourceOrder by mutableIntStateOf(0)
    var artistBioPriority by mutableIntStateOf(0) // 0=网易云优先 1=QQ 优先
    var directPlay by mutableStateOf(true)
    var lyricTranslation by mutableStateOf(true)
    var lyricDelayMs by mutableIntStateOf(2200)
    var lyricFontStep by mutableIntStateOf(1)
    var lyricOffsetMs by mutableIntStateOf(0)
    var defaultQualityLabel by mutableStateOf("极高 320k")
    var defaultFormatLabel by mutableStateOf("原始格式")
    var cacheSizeText by mutableStateOf("0.0 MB")
    var offlineCacheText by mutableStateOf("0.0 MB")
    var neteaseBadge by mutableStateOf("未绑定")
    var qqBadge by mutableStateOf("未绑定")
    var neteaseBound by mutableStateOf(false)
    var qqBound by mutableStateOf(false)
    var accountActive by mutableStateOf(false)
    var mergeUndoCount by mutableIntStateOf(0)
    var historyCount by mutableIntStateOf(0)
    var backupStatusText by mutableStateOf("资料库保存在本机")
    var statusBanner by mutableStateOf("")
    var downloadRunning by mutableStateOf(false)
    var downloadPaused by mutableStateOf(false)
    var extPlaylistStatus by mutableStateOf("")

    // 歌词
    internal var lyricsSheet by mutableStateOf(Lyrics.EMPTY)
    var lyricsLoading by mutableStateOf(false)
    var lyricsIsGuide by mutableStateOf(false)

    // 音质 / 音效
    internal var soundProfile by mutableStateOf(SoundProfile())
    var soundVersion by mutableIntStateOf(0)

    // 数据刷新版本与回调
    var libRevision by mutableLongStateOf(0L)
    var listeningRevision by mutableLongStateOf(0L)
    var coverRevision by mutableLongStateOf(0L)
    val queueIds = mutableStateListOf<Int>()
    internal var libRef by mutableStateOf<Library?>(null)
    internal var listeningRef: Listening = Listening()
    var coverLookup: ((Int, Boolean) -> Bitmap?)? = null
    var urlCoverLookup: ((String, Boolean) -> Bitmap?)? = null
    var fusionContains: ((OnlineTrack) -> Boolean)? = null
    var fusionSelecting by mutableStateOf(false)
    var fusionCount by mutableIntStateOf(0)

    // 主页可拆卸模块顺序
    val homeModules = mutableStateListOf<String>().apply {
        addAll(DEFAULT_HOME_MODULES.split(","))
    }

    // 搜索与歌手
    var searchQuery by mutableStateOf("")
    var searchSourceMask by mutableIntStateOf(0) // 0=全部 2=本地 4=网易云 8=QQ
    var onlineStatus by mutableStateOf("")
    val onlineResults = mutableStateListOf<OnlineTrack>()
    val artistResults = mutableStateListOf<ArtistInfo>()
    var activeArtist by mutableStateOf<ArtistInfo?>(null)
    var artistLoading by mutableStateOf(false)
    var artistBioExpanded by mutableStateOf(false)

    // 歌单 / 收藏 / 下载
    var extLoading by mutableStateOf(false)
    var extTracksLoading by mutableStateOf(false)
    var extRetry by mutableStateOf(false)
    var activeExtPlaylist by mutableStateOf<RemotePlaylist?>(null)
    var activeExtRevision by mutableIntStateOf(0)
    var activeLocalPlaylistId by mutableStateOf("")
    var pendingOnlineTrack by mutableStateOf<OnlineTrack?>(null)
    var pendingPickSongIdx by mutableIntStateOf(-1)
    var quickFolderName by mutableStateOf("跨平台收藏")
    val neteaseCreated = mutableStateListOf<RemotePlaylist>()
    val neteaseSubscribed = mutableStateListOf<RemotePlaylist>()
    val qqPlaylists = mutableStateListOf<RemotePlaylist>()
    val qqSubscribed = mutableStateListOf<RemotePlaylist>()
    val bookmarks = mutableStateListOf<RemotePlaylist>()
    val feed = mutableStateListOf<RemotePlaylist>()
    internal val downloadTasks = mutableStateListOf<DownloadQueue.Task>()
    val offlineIds = mutableStateListOf<Int>()
    val offlineSizes = mutableMapOf<Int, String>()
    val savedAlbumKeys = mutableStateListOf<String>()
    val exportSelected = mutableStateListOf<Int>()

    fun accentColor(): Color = when (accentMode) {
        Theme.ACCENT_CORAL -> Color(Theme.CORAL)
        Theme.ACCENT_SILVER -> Color(Theme.SILVER)
        else -> Color(currentPalette.accent)
    }

    fun ambientColor(): Color = Color(currentPalette.ambient)
    fun glowColor(): Color = Color(currentPalette.glow)

    fun onAccentColor(): Color {
        val c = accentColor()
        val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
        return if (lum > 0.62f) Color(0xFF0B0C10) else Color(0xFFFAFAFC)
    }

    fun setHomeModulesFromCsv(csv: String?) {
        val valid = ALL_HOME_MODULES.map { it.id }.toSet()
        val parsed = (csv ?: "").split(",").map { it.trim() }.filter { it in valid }.distinct()
        if (homeModules == parsed) return
        homeModules.clear()
        if (parsed.isEmpty()) homeModules.addAll(DEFAULT_HOME_MODULES.split(","))
        else homeModules.addAll(parsed)
    }

    fun homeModulesCsv(): String = homeModules.joinToString(",")

    fun anyOverlayOpen(): Boolean =
        showSearch || showSettings || showHomeEditor || showQueue || showSound ||
            showDownloads || showQuality || showArtist || showCalendar || showImportHub ||
            showExtPlaylist || showLocalPlaylist || showPickPlaylist || showOnlineAction

    fun closeTopOverlay(): Boolean {
        return when {
            showHomeEditor -> { showHomeEditor = false; true }
            showPickPlaylist -> { showPickPlaylist = false; true }
            showOnlineAction -> { showOnlineAction = false; true }
            showArtist -> { showArtist = false; true }
            showExtPlaylist -> { showExtPlaylist = false; true }
            showLocalPlaylist -> { showLocalPlaylist = false; true }
            showDownloads -> { showDownloads = false; true }
            showSound -> { showSound = false; true }
            showQuality -> { showQuality = false; true }
            showQueue -> { showQueue = false; true }
            showCalendar -> { showCalendar = false; true }
            showImportHub -> { showImportHub = false; true }
            showSettings -> { showSettings = false; true }
            showSearch -> { showSearch = false; true }
            playerExpanded && playerMode == 2 -> { playerMode = artworkMode; true }
            playerExpanded -> { playerExpanded = false; true }
            selectedTab == 2 && libraryFilter != 2 -> { libraryFilter = 2; true }
            selectedTab != 0 -> { selectedTab = 0; true }
            else -> false
        }
    }
}

/** UI 向宿主 Activity 发送的统一回调接口（零耦合）。 */
interface AppActions {
    fun onPlaySong(index: Int, queue: List<Int>?)
    fun onTogglePlay()
    fun onNext()
    fun onPrev()
    fun onSeek(ms: Int)
    fun onToggleLike(index: Int)
    fun onCycleMode()
    fun onChangeTier(tier: Int)
    fun onCacheCurrent()
    fun onToggleSaveAlbum()
    fun onRemoveAlbumKey(songIndex: Int)
    fun onImportLyrics()
    fun onOpenImportAudio()
    fun onOpenPlaylistDownload()
    fun onOpenCsv(isNetease: Boolean)
    fun onOpenLocalPlaylist(id: String)
    fun onCreatePlaylist()
    fun onRenamePlaylist(id: String)
    fun onDeletePlaylist(id: String)
    fun onSyncLocalPlaylist(id: String)
    fun onToggleSongInPlaylist(playlistId: String, songIndex: Int)
    fun onOpenExternalPlaylist(rp: RemotePlaylist)
    fun onRefreshExternalPlaylists()
    fun onRotateFeed()
    fun onBookmarkExternalPlaylist(rp: RemotePlaylist)
    fun onRefreshExternalTracks(rp: RemotePlaylist)
    fun onSaveRemoteSnapshot(rp: RemotePlaylist)
    fun onDownloadExternalPlaylist(rp: RemotePlaylist)
    fun onPlayExternalAll(rp: RemotePlaylist)
    fun onToggleFusionMode()
    fun onToggleFusionTrack(track: OnlineTrack)
    fun onPickLoadedFusion()
    fun onReviewFusion()
    fun onClearFusion()
    fun onPlayOnlineTrack(track: OnlineTrack, origin: RemotePlaylist?, forceMenu: Boolean)
    fun onPlayPendingTrack()
    fun onQuickSaveOnline(track: OnlineTrack)
    fun onCacheOnlineTrack(track: OnlineTrack)
    fun onLikeOnlineTrack(track: OnlineTrack)
    fun onSetOnlineSourcePref(track: OnlineTrack, pref: Int)
    fun onSearchQueryChanged(query: String)
    fun onSearchSubmit(query: String)
    fun onOpenArtist(artist: ArtistInfo)
    fun onOpenArtistByName(rawName: String, origins: Int)
    fun onPlayArtistAll(artist: ArtistInfo)
    fun onOpenAccounts()
    fun onSetAccentMode(mode: Int)
    fun onSetBackdropMode(mode: Int)
    fun onSetReduceMotion(on: Boolean)
    fun onSetHaptics(on: Boolean)
    fun onSetAutoSync(on: Boolean)
    fun onCycleSourceOrder()
    fun onCycleBioPriority()
    fun onCycleLyricDelay()
    fun onCycleLyricFontStep()
    fun onAdjustLyricOffset(deltaMs: Int)
    fun onCycleStorageLimit()
    fun onToggleUsb()
    fun onSetDirectPlay(on: Boolean)
    fun onSetTranslation(on: Boolean)
    fun onClearCache()
    fun onClearHistory()
    fun onUndoMerge()
    fun onBackupExport()
    fun onBackupImport()
    fun onCheckUpdates()
    fun onVerifyApk()
    fun onSoundChanged()
    fun onImportAutoEq()
    fun onClearAutoEq()
    fun onPauseDownload()
    fun onCancelDownload()
    fun onRetryAllDownloads()
    fun onClearDoneDownloads()
    fun onDownloadTaskAction(taskId: String)
    fun onRemoveOffline(songIndex: Int)
    fun onExportSelectedMp3()
    fun onSaveHomeModules(csv: String)
    fun onPickFolder()
    fun onClearSearch()
    fun onRemoveQueueSong(songIndex: Int)
    fun onToggleFold(bit: Int)
    fun onSetPlaylistPlatform(value: Int)
    fun onShuffleAll()
}
