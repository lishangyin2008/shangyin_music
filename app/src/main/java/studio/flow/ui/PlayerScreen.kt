package studio.flow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import studio.flow.provider.OnlineTrack

/** 全屏沉浸式播放页：支持 封面 / 独立黑胶唱片 / 歌词 三模式自由切换。 */
@Composable
fun PlayerScreen(
    state: AppState,
    actions: AppActions,
    onDismiss: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var dragDown by remember { mutableFloatStateOf(0f) }
    var scrubTargetMs by remember { mutableStateOf<Int?>(null) }
    var zenActive by remember { mutableStateOf(false) }
    var lastTouchAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // 歌词模式静止后自动进入全屏沉浸歌词（按用户设定 lyricDelayMs，默认 2.2s–4s）
    LaunchedEffect(state.playerMode, lastTouchAt, state.lyricDelayMs, state.isPlaying) {
        zenActive = false
        if (state.playerMode == 2 && state.lyricDelayMs > 0 && state.isPlaying) {
            delay(state.lyricDelayMs.toLong().coerceAtLeast(1800L))
            zenActive = true
        }
    }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (zenActive && state.playerMode == 2) 0.14f else 1f,
        animationSpec = tween(420),
        label = "zenAlpha",
    )

    val offsetY by animateFloatAsState(
        targetValue = dragDown,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "playerDragY",
    )

    val touchWake = {
        lastTouchAt = System.currentTimeMillis()
        zenActive = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = offsetY }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { touchWake() })
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, delta ->
                        if (dragDown > 0f || delta > 0f) {
                            dragDown = (dragDown + delta).coerceAtLeast(0f)
                        }
                    },
                    onDragEnd = {
                        if (dragDown > 180f) onDismiss()
                        dragDown = 0f
                    },
                    onDragCancel = { dragDown = 0f },
                )
            }
    ) {
        // 与主界面共享同一套真实封面模糊 / 真实色系背景，展开收起无黑底闪烁
        BlurredArtworkBackdrop(state = state)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
        ) {
            // 顶部栏：下拉收起 + 三模式切换（封面 / 唱片 / 歌词）+ 菜单
            Row(
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = chromeAlpha },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassSurface(
                    shape = CircleShape,
                    alphaTop = 0.24f,
                    alphaBot = 0.14f,
                    modifier = Modifier.size(38.dp).springClickable(state.reduceMotion, onDismiss),
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "收起播放页",
                        tint = TextPrimary,
                        modifier = Modifier.align(Alignment.Center).size(24.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                SegmentedPill(
                    options = listOf("封面", "唱片", "歌词"),
                    selectedIndex = state.playerMode,
                    accent = state.accentColor(),
                    reduceMotion = state.reduceMotion,
                    onSelect = {
                        touchWake()
                        state.playerMode = it
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Box {
                    GlassSurface(
                        shape = CircleShape,
                        alphaTop = 0.24f,
                        alphaBot = 0.14f,
                        modifier = Modifier.size(38.dp).springClickable(state.reduceMotion) {
                            touchWake()
                            menuOpen = true
                        },
                    ) {
                        Icon(
                            Icons.Rounded.MoreHoriz,
                            contentDescription = "播放选项",
                            tint = TextPrimary,
                            modifier = Modifier.align(Alignment.Center).size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        modifier = Modifier.background(Color(0xFF1A1C24)),
                    ) {
                        DropdownMenuItem(
                            text = { Text("切换音质（${QualityPlan.NAMES.getOrElse(state.preferredTier) { "HD" }}）", color = TextPrimary) },
                            onClick = { menuOpen = false; state.showQuality = true },
                        )
                        DropdownMenuItem(
                            text = { Text(if (state.currentCached) "已离线缓存" else "下载缓存本曲", color = TextPrimary) },
                            enabled = !state.currentLocal && !state.currentCaching,
                            onClick = { menuOpen = false; actions.onCacheCurrent() },
                        )
                        DropdownMenuItem(
                            text = { Text("加入歌单", color = TextPrimary) },
                            onClick = {
                                menuOpen = false
                                state.pendingPickSongIdx = state.currentSongIndex
                                state.showPickPlaylist = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (state.currentAlbumSaved) "已摆上唱片架" else "收藏专辑到唱片架", color = TextPrimary) },
                            onClick = { menuOpen = false; actions.onToggleSaveAlbum() },
                        )
                        DropdownMenuItem(
                            text = { Text("导入本地 LRC / TTML 歌词", color = TextPrimary) },
                            onClick = { menuOpen = false; actions.onImportLyrics() },
                        )
                        DropdownMenuItem(
                            text = { Text("听感与均衡器 (AutoEq)", color = TextPrimary) },
                            onClick = { menuOpen = false; state.showSound = true },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 中部主舞台：封面 / 独立黑胶唱片 / 歌词
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = state.playerMode,
                    transitionSpec = {
                        fadeIn(tween(if (state.reduceMotion) 0 else 280)) togetherWith
                            fadeOut(tween(if (state.reduceMotion) 0 else 220))
                    },
                    label = "playerStage",
                ) { mode ->
                    when (mode) {
                        1 -> TurntableStage(state = state, actions = actions)
                        2 -> LyricsStage(
                            state = state,
                            actions = actions,
                            onWake = touchWake,
                            onScrubPreview = { scrubTargetMs = it },
                        )
                        else -> CoverHeroStage(state = state, actions = actions)
                    }
                }
            }

            // 歌曲信息（在歌词沉浸模式下轻柔淡出）
            AnimatedVisibility(visible = !(zenActive && state.playerMode == 2)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.currentTitle,
                                color = TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = state.currentArtist.ifBlank { "未知歌手" },
                                color = TextSecondary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        touchWake()
                                        val origins = state.libRef?.songs?.getOrNull(state.currentSongIndex)?.origins
                                            ?: (OnlineTrack.Platform.NETEASE.originBit or OnlineTrack.Platform.QQ.originBit)
                                        actions.onOpenArtistByName(state.currentArtist, origins)
                                    }
                                    .padding(vertical = 2.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x1CFFFFFF))
                                .springClickable(state.reduceMotion) {
                                    touchWake()
                                    actions.onToggleLike(state.currentSongIndex)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.currentLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "喜欢",
                                tint = if (state.currentLiked) Color(Theme.CORAL) else TextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    // 真实音源与音质标签（点击切换音质）
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        GlassSurface(
                            shape = CircleShape,
                            alphaTop = 0.22f,
                            alphaBot = 0.14f,
                            modifier = Modifier.springClickable(state.reduceMotion) {
                                touchWake()
                                state.showQuality = true
                            },
                        ) {
                            Text(
                                text = buildString {
                                    append(state.sourceLabel)
                                    if (state.isBuffering) append(" · 缓冲中…")
                                    else if (state.qualityDetails.isNotBlank()) append(" · ").append(state.qualityDetails.substringBefore("·").trim())
                                },
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // 进度条（歌词手动滑动时叠加淡淡的虚影目标指示条！）
                    PlayerProgressBar(
                        state = state,
                        scrubPreviewMs = scrubTargetMs,
                        onSeek = {
                            touchWake()
                            scrubTargetMs = null
                            actions.onSeek(it)
                        },
                    )

                    // 播放控制按钮组
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).springClickable(state.reduceMotion) {
                                touchWake(); actions.onCycleMode()
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            val icon = when (state.playMode) {
                                1 -> Icons.Rounded.RepeatOne
                                2 -> Icons.Rounded.Shuffle
                                else -> Icons.Rounded.Repeat
                            }
                            Icon(icon, "播放模式", tint = if (state.playMode == 0) TextSecondary else state.accentColor(), modifier = Modifier.size(22.dp))
                        }
                        Box(
                            modifier = Modifier.size(54.dp).springClickable(state.reduceMotion) {
                                touchWake(); actions.onPrev()
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, "上一首", tint = TextPrimary, modifier = Modifier.size(34.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f))
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.94f))
                                .springClickable(state.reduceMotion) {
                                    touchWake(); actions.onTogglePlay()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = Color(0xFF0A0B0F),
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Box(
                            modifier = Modifier.size(54.dp).springClickable(state.reduceMotion) {
                                touchWake(); actions.onNext()
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SkipNext, "下一首", tint = TextPrimary, modifier = Modifier.size(34.dp))
                        }
                        Box(
                            modifier = Modifier.size(44.dp).springClickable(state.reduceMotion) {
                                touchWake(); state.showQueue = true
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.QueueMusic, "播放队列", tint = TextSecondary, modifier = Modifier.size(23.dp))
                        }
                    }

                    // 底部快捷工具行
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerUtilityIcon(Icons.Rounded.Equalizer, "听感") { touchWake(); state.showSound = true }
                        PlayerUtilityIcon(
                            if (state.currentCached) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            if (state.currentCached) "已缓存" else "缓存",
                        ) {
                            touchWake()
                            if (!state.currentLocal && !state.currentCaching) actions.onCacheCurrent()
                        }
                        PlayerUtilityIcon(
                            if (state.currentAlbumSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                            "唱片架",
                        ) { touchWake(); actions.onToggleSaveAlbum() }
                        PlayerUtilityIcon(Icons.Rounded.PlaylistAdd, "歌单") {
                            touchWake()
                            state.pendingPickSongIdx = state.currentSongIndex
                            state.showPickPlaylist = true
                        }
                        PlayerUtilityIcon(Icons.Rounded.Lyrics, "歌词") {
                            touchWake()
                            state.playerMode = if (state.playerMode == 2) 0 else 2
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverHeroStage(state: AppState, actions: AppActions) {
    val coverScale by animateFloatAsState(
        targetValue = if (state.isPlaying || state.reduceMotion) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "coverBreath",
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // 使用柔和透明边框替代生硬纯黑投影，杜绝展开瞬间的黑色阴影闪烁
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                }
                .clip(RoundedCornerShape(24.dp))
                .border(0.9.dp, Color(0x40FFFFFF), RoundedCornerShape(24.dp))
                .clickable { actions.onTogglePlay() },
        ) {
            CoverArtImage(
                state = state,
                songIndex = state.currentSongIndex,
                large = true,
                cornerRadius = 24.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 独立黑胶唱片机页面：同心密纹黑胶盘 + 双侧各向异性光带 + 中心封面圆标 + 金属唱臂联动旋转。 */
@Composable
private fun TurntableStage(state: AppState, actions: AppActions) {
    var discAngle by remember { mutableFloatStateOf(0f) }
    val playing = state.isPlaying && !state.reduceMotion

    // 暂停时停在当前角度不归零回弹，播放时恒定 33 1/3 RPM 柔和旋转（约 22s 一圈）
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            discAngle = (discAngle + dt * 16.5f) % 360f
        }
    }

    val armAngle by animateFloatAsState(
        targetValue = if (state.isPlaying) 23f else 0f,
        animationSpec = if (state.reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "toneArm",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { actions.onTogglePlay() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 唱机底座暗光晕圈
        Box(
            modifier = Modifier
                .size(294.dp)
                .clip(CircleShape)
                .background(Color(0x18FFFFFF))
                .border(0.8.dp, Color(0x22FFFFFF), CircleShape)
        )

        // 旋转黑胶盘本体
        Box(
            modifier = Modifier
                .size(278.dp)
                .graphicsLayer { rotationZ = discAngle },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color(0xFF1A1C22),
                        0.55f to Color(0xFF0A0B0F),
                        0.92f to Color(0xFF181A20),
                        1f to Color(0xFF050507),
                    ),
                    radius = r,
                )
                // 真实感同心密纹
                for (i in 0 until 22) {
                    val gr = r * (0.97f - i * 0.025f)
                    drawCircle(
                        color = if (i % 5 == 0) Color(0x24FFFFFF) else Color(0x0DFFFFFF),
                        radius = gr,
                        style = Stroke(width = if (i % 5 == 0) 1.2f else 0.7f),
                    )
                }
                // 对向高光反光扇带
                rotate(degrees = 32f) {
                    drawArc(
                        color = Color(0x20FFFFFF),
                        startAngle = -18f,
                        sweepAngle = 36f,
                        useCenter = true,
                    )
                    drawArc(
                        color = Color(0x18FFFFFF),
                        startAngle = 162f,
                        sweepAngle = 36f,
                        useCenter = true,
                    )
                }
                drawCircle(
                    color = Color(0x50FFFFFF),
                    radius = r - 1f,
                    style = Stroke(width = 1.6f),
                )
            }
            // 中心封面圆标
            CoverArtImage(
                state = state,
                songIndex = state.currentSongIndex,
                large = true,
                cornerRadius = 60.dp,
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .border(2.dp, Color(0x55FFFFFF), CircleShape),
            )
            // 金属主轴孔
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFD8DAE0))
                    .border(2.dp, Color(0xFF15161B), CircleShape)
            )
        }

        // 右上角金属唱臂（配重尾翼 + 投影 + 折角唱头，播放时自动落针）
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 18.dp)
                .size(width = 132.dp, height = 210.dp)
        ) {
            val pivot = Offset(size.width * 0.70f, 34.dp.toPx())
            drawCircle(Color(0x55000000), radius = 21.dp.toPx(), center = Offset(pivot.x + 2.dp.toPx(), pivot.y + 4.dp.toPx()))
            drawCircle(Color(0xFF23262F), radius = 19.dp.toPx(), center = pivot)
            drawCircle(Color(0x70FFFFFF), radius = 19.dp.toPx(), center = pivot, style = Stroke(1.4f))
            drawCircle(Color(0xFFDDE0E6), radius = 7.dp.toPx(), center = pivot)
            rotate(degrees = armAngle, pivot = pivot) {
                val tail = Offset(pivot.x + 4.dp.toPx(), pivot.y - 22.dp.toPx())
                val elbow = Offset(pivot.x - 10.dp.toPx(), pivot.y + 106.dp.toPx())
                val head = Offset(pivot.x - 32.dp.toPx(), pivot.y + 138.dp.toPx())
                val tip = Offset(head.x - 8.dp.toPx(), head.y + 12.dp.toPx())
                // 柔和投影
                val sh = Offset(4.dp.toPx(), 6.dp.toPx())
                drawLine(Color(0x44000000), pivot + sh, elbow + sh, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0x44000000), elbow + sh, head + sh, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                // 配重尾块
                drawLine(Color(0xFF6B7080), pivot, tail, strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFFC8CCD6), tail, Offset(tail.x + 1.dp.toPx(), tail.y - 4.dp.toPx()), strokeWidth = 12.dp.toPx(), cap = StrokeCap.Butt)
                // 金属主唱臂
                drawLine(Color(0xFFDCE0E8), pivot, elbow, strokeWidth = 4.6.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xFFB4B9C6), elbow, head, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                // 唱头壳
                drawLine(Color(0xFF282B36), head, tip, strokeWidth = 10.dp.toPx(), cap = StrokeCap.Round)
                drawLine(state.accentColor(), Offset(head.x - 2.dp.toPx(), head.y + 3.dp.toPx()), Offset(tip.x + 1.dp.toPx(), tip.y - 1.dp.toPx()), strokeWidth = 4.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

/** 同步逐字歌词页：支持翻译、点击跳转、手动滚动时淡淡时间指示线与预览虚影进度。 */
@Composable
private fun LyricsStage(
    state: AppState,
    actions: AppActions,
    onWake: () -> Unit,
    onScrubPreview: (Int?) -> Unit,
) {
    val sheet = state.lyricsSheet
    val lines = sheet.lines
    val listState = rememberLazyListState()
    val pos = (state.positionMs + state.lyricOffsetMs).coerceAtLeast(0)
    val activeIdx = remember(sheet, pos) { sheet.indexAt(pos).coerceAtLeast(0) }
    val userScrolling by remember { derivedStateOf { listState.isScrollInProgress } }

    val fontSizeSp = when (state.lyricFontStep) {
        0 -> 19f
        2 -> 25f
        3 -> 28f
        else -> 22f
    }

    // 仅在非手动拖动时平滑跟随当前行
    LaunchedEffect(activeIdx, userScrolling) {
        if (!userScrolling && lines.isNotEmpty() && activeIdx in lines.indices) {
            listState.animateScrollToItem(index = (activeIdx - 2).coerceAtLeast(0))
        }
    }

    // 手动滑动歌词时计算居中行并回传预览时间（驱动底部虚影进度条！）
    val previewLineIdx by remember(lines.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val centerY = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { ((it.offset + it.size / 2) - centerY).let { d -> kotlin.math.abs(d) } }?.index
        }
    }
    LaunchedEffect(userScrolling, previewLineIdx) {
        if (userScrolling && previewLineIdx != null && previewLineIdx in lines.indices) {
            onWake()
            onScrubPreview(lines[previewLineIdx!!].timeMs)
        } else if (!userScrolling) {
            onScrubPreview(null)
        }
    }

    if (lines.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (state.lyricsLoading) "正在检索歌词…" else "暂无同步歌词",
                    color = TextSecondary,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.height(14.dp))
                PillActionButton(
                    text = "导入本地歌词文件",
                    primary = false,
                    accent = state.accentColor(),
                    onAccent = state.onAccentColor(),
                    reduceMotion = state.reduceMotion,
                    onClick = { actions.onImportLyrics() },
                )
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 120.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lines, key = { idx, line -> "${line.timeMs}:$idx" }) { idx, line ->
                val isCurrent = idx == activeIdx
                val nextTime = if (idx + 1 < lines.size) lines[idx + 1].timeMs else (pos + 4000)
                val targetAlpha = if (isCurrent) 1f else if (userScrolling) 0.72f else 0.36f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onWake()
                            onScrubPreview(null)
                            actions.onSeek((line.timeMs - state.lyricOffsetMs).coerceAtLeast(0))
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    if (isCurrent && line.marks != null && line.marks.isNotEmpty()) {
                        val cursor = line.cursor(pos, nextTime).toInt().coerceIn(0, line.text.length)
                        val annotated = buildAnnotatedString {
                            withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Bold)) {
                                append(line.text.substring(0, cursor))
                            }
                            withStyle(SpanStyle(color = TextPrimary.copy(alpha = 0.42f), fontWeight = FontWeight.Bold)) {
                                append(line.text.substring(cursor))
                            }
                        }
                        Text(
                            text = annotated,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.32f).sp,
                        )
                    } else {
                        Text(
                            text = line.text,
                            color = TextPrimary.copy(alpha = targetAlpha),
                            fontSize = (if (isCurrent) fontSizeSp else fontSizeSp - 2.5f).sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                            lineHeight = (fontSizeSp * 1.28f).sp,
                        )
                    }
                    if (state.lyricTranslation && !line.trans.isNullOrBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = line.trans,
                            color = TextSecondary.copy(alpha = if (isCurrent) 0.92f else 0.45f),
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }

        // 手动滚动歌词时的淡淡时间指示线与时间胶囊
        if (userScrolling && previewLineIdx != null && previewLineIdx in lines.indices) {
            val targetMs = lines[previewLineIdx!!].timeMs
            Row(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(0.8.dp)
                        .background(state.accentColor().copy(alpha = 0.36f))
                )
                Spacer(Modifier.width(8.dp))
                GlassSurface(shape = CircleShape, alphaTop = 0.56f, alphaBot = 0.42f) {
                    Text(
                        text = Library.clock(targetMs),
                        color = state.accentColor(),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerProgressBar(
    state: AppState,
    scrubPreviewMs: Int?,
    onSeek: (Int) -> Unit,
) {
    val dur = state.durationMs.coerceAtLeast(1)
    var draggingValue by remember { mutableStateOf<Float?>(null) }
    val curFraction = (draggingValue ?: (state.positionMs.toFloat() / dur)).coerceIn(0f, 1f)
    val previewFraction = scrubPreviewMs?.let { (it.toFloat() / dur).coerceIn(0f, 1f) }
    val trackHeight by animateFloatAsState(
        targetValue = if (draggingValue != null) 7f else 4f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "scrubberHeight",
    )

    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(dur) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeek((frac * dur).toInt())
                    }
                }
                .pointerInput(dur) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            draggingValue = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            draggingValue = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val target = draggingValue?.let { (it * dur).toInt() }
                            draggingValue = null
                            if (target != null) onSeek(target)
                        },
                        onDragCancel = { draggingValue = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                val cy = size.height / 2f
                val th = trackHeight.dp.toPx()
                val cr = androidx.compose.ui.geometry.CornerRadius(th / 2f, th / 2f)
                // 背景底轨
                drawRoundRect(
                    color = Color(0x32FFFFFF),
                    topLeft = Offset(0f, cy - th / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width, th),
                    cornerRadius = cr,
                )
                // 手动滚动歌词时的虚影目标指示条
                if (previewFraction != null) {
                    val hi = maxOf(curFraction, previewFraction)
                    drawRoundRect(
                        color = state.accentColor().copy(alpha = 0.34f),
                        topLeft = Offset(0f, cy - th / 2f),
                        size = androidx.compose.ui.geometry.Size(size.width * hi, th),
                        cornerRadius = cr,
                    )
                }
                // 当前播放进度条
                val activeW = (size.width * curFraction).coerceAtLeast(if (curFraction > 0f) th else 0f)
                if (activeW > 0f) {
                    drawRoundRect(
                        color = if (previewFraction != null) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.92f),
                        topLeft = Offset(0f, cy - th / 2f),
                        size = androidx.compose.ui.geometry.Size(activeW, th),
                        cornerRadius = cr,
                    )
                }
                // 精致小圆点滑块
                val thumbR = (if (draggingValue != null) 7.dp else 4.5.dp).toPx()
                val tx = (size.width * curFraction).coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
                drawCircle(color = Color.White, radius = thumbR, center = Offset(tx, cy))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = Library.clock(((draggingValue ?: curFraction) * dur).toInt()),
                color = TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = if (scrubPreviewMs != null) "预览 ${Library.clock(scrubPreviewMs)}" else Library.clock(dur),
                color = if (scrubPreviewMs != null) state.accentColor() else TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun PlayerUtilityIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = TextTertiary, fontSize = 10.sp)
    }
}
