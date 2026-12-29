package studio.flow

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.absoluteValue

/** 模块化可拆卸首页：按 state.homeModules 顺序渲染，可自由隐藏、添加与排序。 */
@Composable
fun HomeScreen(
    state: AppState,
    actions: AppActions,
    topPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenShelf: () -> Unit,
) {
    val lib = state.libRef
    val modules = state.homeModules.toList()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topPadding.calculateTopPadding(),
            bottom = 166.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(key = "header") {
            TopHeaderBar(
                title = "ShangyinMusic",
                state = state,
                extraActionIcon = Icons.Rounded.Tune,
                extraActionDesc = "编辑主页模块",
                onExtraAction = { state.showHomeEditor = true },
                onSearch = onOpenSearch,
                onSettings = onOpenSettings,
            )
        }

        items(modules, key = { it }) { moduleId ->
            when (moduleId) {
                "hero_deck" -> if (lib != null) HeroDeckModule(state, lib, actions, onOpenPlayer)
                "continue_listen" -> if (lib != null) ContinueListenModule(state, lib, actions)
                "vinyl_shelf" -> if (lib != null) VinylShelfPreviewModule(state, lib, onOpenShelf, actions)
                "recommend" -> RecommendModule(state, actions)
                "calendar" -> CalendarBannerModule(state)
            }
        }

    }
}

@Composable
private fun HeroDeckModule(
    state: AppState,
    lib: Library,
    actions: AppActions,
    onOpenPlayer: () -> Unit,
) {
    val deck = remember(state.libRevision) {
        lib.deck.filter { it >= 0 && it < lib.songs.size }.ifEmpty { listOf(0) }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { deck.size })

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 36.dp),
            pageSpacing = 14.dp,
            modifier = Modifier.fillMaxWidth().height(292.dp),
        ) { page ->
            val songIdx = deck[page]
            val song = lib.songs[songIdx]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val scale = (1f - pageOffset * 0.09f).coerceIn(0.86f, 1f)
            val alpha = (1f - pageOffset * 0.35f).coerceIn(0.55f, 1f)
            val isThisPlaying = state.isPlaying && state.currentSongIndex == songIdx

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        if (!state.reduceMotion) {
                            rotationY = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction) * -8f
                            cameraDistance = 12f * density
                        }
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .border(0.9.dp, Color(0x48FFFFFF), RoundedCornerShape(26.dp))
                    .springClickable(state.reduceMotion) {
                        if (state.currentSongIndex == songIdx) {
                            if (!state.isPlaying) actions.onTogglePlay()
                            onOpenPlayer()
                        } else {
                            actions.onPlaySong(songIdx, deck)
                            onOpenPlayer()
                        }
                    },
            ) {
                CoverArtImage(
                    state = state,
                    songIndex = songIdx,
                    url = song.coverUrl ?: "",
                    large = true,
                    cornerRadius = 26.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                // 底部克制暗角渐变保证标题高可读
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(118.dp)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC06070A)))
                        )
                )
                // 左上角极简标签
                val label = if (song.demo() && song.art in Library.LABELS.indices) Library.LABELS[song.art] else song.sources().ifBlank { "精选" }
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                        .clip(CircleShape)
                        .background(Color(0x6606070A))
                        .border(0.6.dp, Color(0x38FFFFFF), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(label, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.name,
                            color = TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist.ifBlank { "未知歌手" },
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.dp, Color(0x50FFFFFF), CircleShape)
                            .springClickable(state.reduceMotion) {
                                if (state.currentSongIndex == songIdx) actions.onTogglePlay()
                                else actions.onPlaySong(songIdx, deck)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isThisPlaying) "暂停" else "播放",
                            tint = TextPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

        // 指示圆点
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(deck.size.coerceAtMost(8)) { i ->
                val active = i == pagerState.currentPage
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .width(if (active) 18.dp else 6.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(if (active) state.accentColor() else Color(0x3DFFFFFF))
                )
            }
        }
    }
}

@Composable
private fun ContinueListenModule(state: AppState, lib: Library, actions: AppActions) {
    val ids = remember(state.libRevision) {
        val list = ArrayList<Int>(3)
        for (h in lib.history) {
            if (h in lib.songs.indices && h !in list) list.add(h)
            if (list.size >= 3) break
        }
        var fallback = 0
        while (list.size < 3 && fallback < lib.songs.size) {
            if (fallback !in list) list.add(fallback)
            fallback++
        }
        list
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = if (lib.history.isNotEmpty()) "接着听" else "随心漫游",
            actionLabel = "随机全部",
            accent = state.accentColor(),
            onAction = { actions.onShuffleAll() },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ids.forEach { songIdx ->
                val song = lib.songs[songIdx]
                Column(
                    modifier = Modifier.weight(1f).springClickable(state.reduceMotion) {
                        actions.onPlaySong(songIdx, ids)
                    }
                ) {
                    CoverArtImage(
                        state = state,
                        songIndex = songIdx,
                        url = song.coverUrl ?: "",
                        cornerRadius = 15.dp,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        song.name,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist.ifBlank { "未知歌手" },
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun VinylShelfPreviewModule(
    state: AppState,
    lib: Library,
    onOpenShelf: () -> Unit,
    actions: AppActions,
) {
    val savedIndices = remember(state.libRevision, state.savedAlbumKeys.toList()) {
        val target = state.savedAlbumKeys.toMutableSet()
        val res = mutableListOf<Int>()
        for (i in lib.songs.indices) {
            if (target.isEmpty()) break
            if (target.remove(CollectionView.key(lib.songs[i]))) res.add(i)
        }
        res
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "我的唱片架",
            actionLabel = "展开全部",
            accent = state.accentColor(),
            onAction = onOpenShelf,
        )
        if (savedIndices.isEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                alphaTop = 0.14f,
                alphaBot = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .springClickable(state.reduceMotion) { actions.onToggleSaveAlbum() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.LibraryAdd, null, tint = state.accentColor(), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("把当前专辑摆上唱片架", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("轻点收藏，再到唱片架翻阅", color = TextSecondary, fontSize = 11.5.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = TextTertiary)
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(savedIndices, key = { it }) { songIdx ->
                    val song = lib.songs[songIdx]
                    Column(
                        modifier = Modifier.width(114.dp).springClickable(state.reduceMotion) {
                            state.focusedAlbum = CollectionView.key(song)
                            onOpenShelf()
                        }
                    ) {
                        CoverArtImage(
                            state = state,
                            songIndex = songIdx,
                            url = song.coverUrl ?: "",
                            cornerRadius = 14.dp,
                            modifier = Modifier.size(114.dp),
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            song.album.ifBlank { song.name },
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendModule(state: AppState, actions: AppActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "为你推荐",
            actionLabel = if (state.feed.size > 3) "换一组" else "刷新",
            accent = state.accentColor(),
            onAction = { actions.onRotateFeed() },
        )
        if (state.feed.isEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                alphaTop = 0.12f,
                alphaBot = 0.06f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .springClickable(state.reduceMotion) { actions.onOpenAccounts() },
            ) {
                Text(
                    text = if (state.accountActive) "正在同步网易云与 QQ 推荐歌单，点右上角刷新" else "绑定网易云或 QQ 账号后自动同步推荐歌单",
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.feed.take(3).forEach { rp ->
                    RemotePlaylistCard(
                        state = state,
                        rp = rp,
                        onClick = { actions.onOpenExternalPlaylist(rp) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarBannerModule(state: AppState) {
    @Suppress("UNUSED_EXPRESSION")
    state.listeningRevision
    val today = remember { LocalDate.now() }
    val todayText = remember(state.listeningRevision) { Listening.time(state.listeningRef.day(today)) }
    val ramp = listOf(
        Color(0x14FFFFFF), Color(0xFF224044), Color(0xFF2A6161),
        Color(0xFF408C83), Color(0xFF68BCAA), Color(0xFFA9F1D9),
    )

    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        alphaTop = 0.18f,
        alphaBot = 0.10f,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .springClickable(state.reduceMotion) { state.showCalendar = true },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("今日听歌", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(todayText, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in 0 until 7) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (row in 0 until 3) {
                            val idx = col * 3 + row
                            val shade = Listening.shade(state.listeningRef.day(today.minusDays((20 - idx).toLong())))
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(ramp[shade.coerceIn(0, 5)])
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = TextTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun HomeEditorSheet(state: AppState, actions: AppActions) {
    val active = state.homeModules.toList()
    val hidden = ALL_HOME_MODULES.filter { it.id !in active }
    val metaById = remember { ALL_HOME_MODULES.associateBy { it.id } }

    ModalGlassSheet(
        title = "编辑主页模块",
        subtitle = "自由拆卸、恢复与调整顺序",
        onDismiss = { state.showHomeEditor = false },
        headerAction = {
            Text(
                text = "恢复默认",
                color = state.accentColor(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        state.setHomeModulesFromCsv(DEFAULT_HOME_MODULES)
                        actions.onSaveHomeModules(state.homeModulesCsv())
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("当前显示（${active.size}）", color = TextTertiary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            itemsIndexed(active, key = { _, id -> "a:$id" }) { idx, id ->
                val meta = metaById[id] ?: return@itemsIndexed
                GlassSurface(shape = RoundedCornerShape(18.dp), alphaTop = 0.16f, alphaBot = 0.08f) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(meta.title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(meta.subtitle, color = TextTertiary, fontSize = 11.5.sp)
                        }
                        if (idx > 0) {
                            Icon(
                                Icons.Rounded.ArrowUpward, "上移", tint = TextSecondary,
                                modifier = Modifier.size(30.dp).padding(4.dp).clickable {
                                    val copy = active.toMutableList()
                                    val tmp = copy[idx - 1]; copy[idx - 1] = copy[idx]; copy[idx] = tmp
                                    state.homeModules.clear(); state.homeModules.addAll(copy)
                                    actions.onSaveHomeModules(state.homeModulesCsv())
                                },
                            )
                        }
                        if (idx < active.lastIndex) {
                            Icon(
                                Icons.Rounded.ArrowDownward, "下移", tint = TextSecondary,
                                modifier = Modifier.size(30.dp).padding(4.dp).clickable {
                                    val copy = active.toMutableList()
                                    val tmp = copy[idx + 1]; copy[idx + 1] = copy[idx]; copy[idx] = tmp
                                    state.homeModules.clear(); state.homeModules.addAll(copy)
                                    actions.onSaveHomeModules(state.homeModulesCsv())
                                },
                            )
                        }
                        Icon(
                            Icons.Rounded.Close, "移除", tint = DangerRed,
                            modifier = Modifier.size(30.dp).padding(4.dp).clickable {
                                if (active.size > 1) {
                                    state.homeModules.remove(id)
                                    actions.onSaveHomeModules(state.homeModulesCsv())
                                }
                            },
                        )
                    }
                }
            }
            if (hidden.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("已拆卸（点击添加）", color = TextTertiary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                items(hidden, key = { "h:${it.id}" }) { meta ->
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        alphaTop = 0.10f,
                        alphaBot = 0.05f,
                        modifier = Modifier.clickable {
                            state.homeModules.add(meta.id)
                            actions.onSaveHomeModules(state.homeModulesCsv())
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meta.title, color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(meta.subtitle, color = TextTertiary, fontSize = 11.5.sp)
                            }
                            Icon(Icons.Rounded.Add, "添加", tint = state.accentColor(), modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 独立顶级「专辑架」页面：3D 透视唱片架（可抽出黑胶盘与曲目清单）+ 网格唱片墙双视图。 */
@Composable
fun AlbumShelfScreen(
    state: AppState,
    actions: AppActions,
    topPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val lib = state.libRef
    val savedIndices = remember(state.libRevision, state.savedAlbumKeys.toList()) {
        if (lib == null) emptyList()
        else {
            val target = state.savedAlbumKeys.toMutableSet()
            val out = mutableListOf<Int>()
            for (i in lib.songs.indices) {
                if (target.isEmpty()) break
                if (target.remove(CollectionView.key(lib.songs[i]))) out.add(i)
            }
            out
        }
    }
    var pulledOut by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding.calculateTopPadding()),
    ) {
        TopHeaderBar(
            title = "唱片架",
            state = state,
            extraActionIcon = if (state.shelfGridMode) Icons.Rounded.ViewCarousel else Icons.Rounded.GridView,
            extraActionDesc = "切换视图",
            onExtraAction = { pulledOut = false; state.shelfGridMode = !state.shelfGridMode },
            onSearch = onOpenSearch,
            onSettings = onOpenSettings,
        )

        if (lib == null || savedIndices.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 120.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    MiniVinylDisc(state = state, songIndex = state.currentSongIndex, sizeDp = 154f, spin = state.isPlaying && !state.reduceMotion)
                    Spacer(Modifier.height(22.dp))
                    Text("第一张黑胶，留给此刻", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("将正在播放或喜欢的专辑摆上唱片架", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(20.dp))
                    PillActionButton(
                        text = "收藏当前专辑",
                        primary = true,
                        accent = state.accentColor(),
                        onAccent = state.onAccentColor(),
                        reduceMotion = state.reduceMotion,
                        onClick = { actions.onToggleSaveAlbum() },
                    )
                }
            }
            return
        }

        // 顶部摘要与收藏按钮
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已典藏 ${savedIndices.size} 张专辑",
                color = TextSecondary,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (state.currentAlbumSaved) "当前已收藏" else "＋ 收藏当前专辑",
                color = if (state.currentAlbumSaved) TextTertiary else state.accentColor(),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !state.currentAlbumSaved) { actions.onToggleSaveAlbum() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        if (state.shelfGridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 166.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(savedIndices, key = { it }) { songIdx ->
                    val song = lib.songs[songIdx]
                    Column(
                        modifier = Modifier.springClickable(state.reduceMotion) {
                            val key = CollectionView.key(song)
                            val albumTracks = lib.songs.indices.filter { lib.songs[it].playable() && CollectionView.key(lib.songs[it]) == key }
                            if (albumTracks.isNotEmpty()) actions.onPlaySong(albumTracks[0], albumTracks)
                        }
                    ) {
                        CoverArtImage(
                            state = state,
                            songIndex = songIdx,
                            url = song.coverUrl ?: "",
                            large = true,
                            cornerRadius = 18.dp,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(song.album.ifBlank { song.name }, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist.ifBlank { "未知歌手" }, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            val initial = remember(savedIndices) {
                savedIndices.indexOfFirst { CollectionView.key(lib.songs[it]) == state.focusedAlbum }.coerceAtLeast(0)
            }
            val pagerState = rememberPagerState(initialPage = initial, pageCount = { savedIndices.size })
            val thumbs = rememberLazyListState()
            LaunchedEffect(pagerState.isScrollInProgress) {
                if (pagerState.isScrollInProgress) pulledOut = false
            }
            LaunchedEffect(pagerState.settledPage, savedIndices) {
                val page = pagerState.settledPage.coerceIn(savedIndices.indices)
                state.focusedAlbum = CollectionView.key(lib.songs[savedIndices[page]])
                val start = (page - 2).coerceAtLeast(0)
                if (state.reduceMotion) thumbs.scrollToItem(start) else thumbs.animateScrollToItem(start)
            }
            val scope = rememberCoroutineScope()
            val curSongIdx = savedIndices[pagerState.currentPage.coerceIn(0, savedIndices.lastIndex)]
            val curSong = lib.songs[curSongIdx]
            val albumKey = CollectionView.key(curSong)
            val albumTracks = remember(state.libRevision, albumKey) {
                lib.songs.indices.filter { lib.songs[it].playable() && CollectionView.key(lib.songs[it]) == albumKey }
            }
            val pullAnim by animateFloatAsState(
                targetValue = if (pulledOut) 1f else 0f,
                animationSpec = if (state.reduceMotion) tween(0) else spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                label = "sleevePull",
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 14.dp, bottom = 168.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "stage") {
                    // Match the original CollectionView proportions. Keep the spines on a
                    // common baseline and layer the focused sleeve above its neighbours.
                    BoxWithConstraints(Modifier.fillMaxWidth().clipToBounds()) {
                        val edge = minOf(maxWidth * .56f, 262.dp)
                        val inset = (maxWidth - edge) / 2
                        val rail = edge + 31.dp
                        Box(Modifier.fillMaxWidth().height(edge + 64.dp).background(
                            Brush.radialGradient(listOf(state.glowColor().copy(alpha = .16f), Color.Transparent))))
                        Box(Modifier.offset(y = rail).fillMaxWidth().height(30.dp).background(
                            Brush.verticalGradient(listOf(Color(0x1AFFFFFF), Color.Transparent))))
                        HorizontalPager(
                            state = pagerState,
                            pageSize = PageSize.Fixed(edge),
                            contentPadding = PaddingValues(horizontal = inset),
                            pageSpacing = edge * -.36f,
                            beyondViewportPageCount = 2,
                            key = { savedIndices[it] },
                            modifier = Modifier.fillMaxWidth().height(edge + 64.dp),
                        ) { page ->
                            val id = savedIndices[page]
                            val center = page == pagerState.currentPage
                            val offset = page - pagerState.currentPage - pagerState.currentPageOffsetFraction
                            val distance = offset.absoluteValue
                            val tilt = distance.coerceAtMost(1f)
                            val side = if (offset < 0) -1f else 1f
                            val pull = if (center) pullAnim.coerceIn(0f, 1f) else 0f
                            val name = lib.songs[id].album.ifBlank { lib.songs[id].name }
                            Box(Modifier.size(edge).zIndex(5f - distance).graphicsLayer {
                                transformOrigin = TransformOrigin(.5f, 1f)
                                val extra = (distance - 1f).coerceAtLeast(0f)
                                scaleY = (1f - .18f * tilt - .068f * extra - .06f * pull).coerceAtLeast(.58f)
                                scaleX = scaleY * (if (state.reduceMotion) 1f - .63f * tilt else 1f)
                                rotationY = if (state.reduceMotion) 0f else -side * tilt * 68f
                                cameraDistance = 9f * size.width
                                translationX = -size.width * (side * extra * .425f + .19f * pull)
                                translationY = -tilt * 5.dp.toPx()
                                alpha = (1f - tilt * (.15f + .46f * pullAnim) - extra * .14f).coerceIn(.12f, 1f)
                            }.semantics { contentDescription = name }
                                .clickable(onClickLabel = if (!center) "居中" else if (pulledOut) "收回唱片" else "抽出黑胶") {
                                    if (center) pulledOut = !pulledOut
                                    else scope.launch {
                                        if (state.reduceMotion) pagerState.scrollToPage(page)
                                        else pagerState.animateScrollToPage(page)
                                    }
                                }, contentAlignment = Alignment.Center) {
                                if (pull > .001f) Box(Modifier.graphicsLayer {
                                    translationX = size.width * .46f * pull
                                    rotationZ = if (state.reduceMotion) 0f else 117f * pull
                                }) {
                                    MiniVinylDisc(state, id, edge.value * .97f,
                                        pulledOut && state.isPlaying && !state.reduceMotion && state.currentSongIndex in albumTracks)
                                }
                                CoverArtImage(state, id, large = center, cornerRadius = 5.dp,
                                    modifier = Modifier.fillMaxSize())
                                val spine = 4.dp + 10.dp * tilt
                                Box(Modifier.align(if (side > 0) Alignment.CenterStart else Alignment.CenterEnd)
                                    .fillMaxHeight(.99f).width(spine).background(Brush.horizontalGradient(listOf(
                                        Color(0x99000000), Color(0x55FFFFFF), Color(0x39000000), Color.Transparent))))
                                if (center) Box(Modifier.align(Alignment.BottomCenter).offset(y = 26.dp)
                                    .fillMaxWidth().height(24.dp).clipToBounds().graphicsLayer { alpha = .14f * (1 - tilt) }) {
                                    CoverArtImage(state, id, cornerRadius = 4.dp, modifier = Modifier
                                        .requiredSize(edge).graphicsLayer {
                                            scaleY = -1f
                                            translationY = (edge - 24.dp).toPx() / 2f
                                        })
                                }
                            }
                        }
                        Box(Modifier.offset(y = rail).fillMaxWidth().height(3.dp)
                            .background(Brush.verticalGradient(listOf(Color(0x54FFFFFF), Color(0x80000000)))))
                    }
                }

                item(key = "meta") {
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    curSong.album.ifBlank { curSong.name },
                                    color = TextPrimary,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    curSong.artist.ifBlank { "未知歌手" },
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                "${pagerState.currentPage + 1} / ${savedIndices.size}   移出",
                                color = TextTertiary,
                                fontSize = 12.5.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        pulledOut = false
                                        actions.onRemoveAlbumKey(curSongIdx)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillActionButton(
                                text = if (pulledOut) "收起黑胶" else "抽出黑胶",
                                primary = false,
                                accent = state.accentColor(),
                                onAccent = state.onAccentColor(),
                                reduceMotion = state.reduceMotion,
                                onClick = { pulledOut = !pulledOut },
                                modifier = Modifier.weight(1f),
                            )
                            if (pulledOut && albumTracks.isNotEmpty()) PillActionButton(
                                text = "播放专辑 · ${albumTracks.size}",
                                primary = true,
                                accent = state.accentColor(),
                                onAccent = state.onAccentColor(),
                                reduceMotion = state.reduceMotion,
                                onClick = {
                                    if (albumTracks.isNotEmpty()) actions.onPlaySong(albumTracks[0], albumTracks)
                                },
                                modifier = Modifier.weight(1.3f),
                            )
                        }
                    }
                }

                // 缩略定位条
                if (!pulledOut && savedIndices.size > 1) {
                    item(key = "thumbs") {
                        LazyRow(
                            state = thumbs,
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(savedIndices, key = { _, id -> "t:$id" }) { page, id ->
                                val active = page == pagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .size(if (active) 46.dp else 40.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .border(
                                            width = if (active) 1.5.dp else 0.dp,
                                            color = if (active) state.accentColor() else Color.Transparent,
                                            shape = RoundedCornerShape(9.dp),
                                        )
                                        .clickable { scope.launch {
                                            if (state.reduceMotion) pagerState.scrollToPage(page)
                                            else pagerState.animateScrollToPage(page)
                                        } }
                                ) {
                                    CoverArtImage(state = state, songIndex = id, cornerRadius = 8.dp, modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }

                // 专辑曲目
                if (pulledOut && albumTracks.isEmpty()) item {
                    Text("曲库里还没有可播放的曲目", color = TextSecondary, modifier = Modifier.padding(horizontal = 24.dp))
                }
                if (pulledOut) itemsIndexed(albumTracks, key = { _, sid -> "s:$sid" }) { idx, sid ->
                    val s = lib.songs[sid]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { actions.onPlaySong(sid, albumTracks) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (idx < 9) "0${idx + 1}" else "${idx + 1}",
                            color = if (sid == state.currentSongIndex) state.accentColor() else TextTertiary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(28.dp),
                        )
                        Text(
                            text = s.name,
                            color = if (sid == state.currentSongIndex) state.accentColor() else TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (s.time > 0) Library.clock(s.time) else "—",
                            color = TextTertiary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

/** 通用旋转黑胶小盘组件（用于唱片架预览）。 */
@Composable
fun MiniVinylDisc(state: AppState, songIndex: Int, sizeDp: Float, spin: Boolean) {
    val angle = if (spin) rememberInfiniteTransition(label = "miniSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Restart),
        label = "miniVinylAngle",
    ) else null
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .graphicsLayer { rotationZ = angle?.value ?: 0f },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF282A30), Color(0xFF0A0B0E), Color(0xFF040406))),
                radius = r,
            )
            for (i in 0 until 9) {
                val gr = r * (0.95f - i * 0.055f)
                drawCircle(
                    color = if (i % 3 == 0) Color(0x28FFFFFF) else Color(0x10FFFFFF),
                    radius = gr,
                    style = Stroke(width = 1f),
                )
            }
            // 各向异性弧形高光带（不越界）
            rotate(degrees = 32f) {
                drawArc(
                    color = Color(0x22FFFFFF),
                    startAngle = -20f,
                    sweepAngle = 40f,
                    useCenter = true,
                )
                drawArc(
                    color = Color(0x18FFFFFF),
                    startAngle = 160f,
                    sweepAngle = 40f,
                    useCenter = true,
                )
            }
            drawCircle(
                color = Color(0x48FFFFFF),
                radius = r - 0.8f,
                style = Stroke(width = 1.4f),
            )
        }
        CoverArtImage(
            state = state,
            songIndex = songIndex,
            cornerRadius = (sizeDp * 0.22f).dp,
            modifier = Modifier.size((sizeDp * 0.34f).dp).clip(CircleShape),
        )
        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF14151B)))
    }
}
