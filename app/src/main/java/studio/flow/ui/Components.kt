package studio.flow

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import studio.flow.provider.RemotePlaylist

// ─── 统一苹果系克制色彩 Token ────────────────────────────────────────────────
val TextPrimary = Color(0xFFF5F5F7)
val TextSecondary = Color(0xFFB5B8C4)
val TextTertiary = Color(0xFF8C90A0)
val GlassTopBorder = Color(0x66FFFFFF)
val GlassBotBorder = Color(0x14DCE8FF)
val DangerRed = Color(0xFFFF4F64)
val SuccessMint = Color(0xFF34D399)

/** 真实专辑封面模糊背景 / 封面真实色系渐变 / 极简纯黑（绝无歌名哈希假紫色）。 */
@Composable
fun BlurredArtworkBackdrop(state: AppState, modifier: Modifier = Modifier) {
    val ambient by animateColorAsState(
        targetValue = state.ambientColor(),
        animationSpec = tween(durationMillis = if (state.reduceMotion) 0 else 650),
        label = "ambient",
    )
    val glow by animateColorAsState(
        targetValue = state.glowColor(),
        animationSpec = tween(durationMillis = if (state.reduceMotion) 0 else 650),
        label = "glow",
    )
    val mode = state.backdropMode
    val bitmap = state.currentCoverBitmap
    val softBitmap = state.currentPalette.softBackdrop

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF06070A))) {
        when (mode) {
            2 -> {
                // OLED 极简纯黑，仅保留极克制的顶部微弱边缘呼吸感
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color(0xFF0A0B0E), Color(0xFF040406)))
                    )
                )
            }
            1 -> {
                // 纯色系感知渐变（纯黑封面严格保持中性深灰）
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to glow.copy(alpha = 0.56f),
                            0.46f to ambient.copy(alpha = 0.92f),
                            1f to Color(0xFF08090C),
                        )
                    )
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            colors = listOf(glow.copy(alpha = 0.34f), Color.Transparent),
                            radius = 1200f,
                        )
                    )
                )
            }
            else -> {
                // 放大模糊真实封面（API 31+ 原生 RenderEffect 模糊，API 28-30 自动用预模糊低分图）
                val src: Bitmap? = if (Build.VERSION.SDK_INT >= 31) bitmap ?: softBitmap else softBitmap ?: bitmap
                AnimatedContent(
                    targetState = src,
                    transitionSpec = {
                        fadeIn(tween(if (state.reduceMotion) 0 else 580)) togetherWith
                            fadeOut(tween(if (state.reduceMotion) 0 else 520))
                    },
                    label = "backdropArt",
                    modifier = Modifier.fillMaxSize(),
                ) { art ->
                    if (art != null && !art.isRecycled) {
                        val imgModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.42f
                                scaleY = 1.42f
                            }
                            .let {
                                if (Build.VERSION.SDK_INT >= 31) {
                                    it.blur(62.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                } else it
                            }
                        Image(
                            bitmap = art.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = imgModifier,
                        )
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    listOf(ambient.copy(alpha = 0.95f), Color(0xFF08090C))
                                )
                            )
                        )
                    }
                }
                // 保持前景文字高对比的克制暗色遮罩，同时保留真实封面色相与光影轮廓
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color(0x5A06070A),
                            0.38f to Color(0x7806070A),
                            0.74f to Color(0xB606070A),
                            1f to Color(0xDE06070A),
                        )
                    )
                )
            }
        }
    }
}

/** 苹果 Liquid Glass 通透玻璃容器（细微折射顶边 + 低饱和烟熏层）。 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    alphaTop: Float = 0.16f,
    alphaBot: Float = 0.08f,
    borderAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF282C38).copy(alpha = alphaTop + 0.18f),
                        Color(0xFF10131C).copy(alpha = alphaBot + 0.28f),
                    )
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        GlassTopBorder.copy(alpha = 0.42f * borderAlpha),
                        GlassBotBorder.copy(alpha = 0.18f * borderAlpha),
                    )
                ),
                shape = shape,
            ),
        content = content,
    )
}

/** 弹性按压 Modifier。 */
@Composable
fun Modifier.springClickable(
    reduceMotion: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "pressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** 统一封面图片渲染：自动触发懒加载，绝不使用花哨渐变假色块。 */
@Composable
fun CoverArtImage(
    state: AppState,
    songIndex: Int,
    url: String = "",
    large: Boolean = false,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    // 读取 libRevision 触发懒加载完成后的重组
    @Suppress("UNUSED_EXPRESSION")
    state.libRevision
    val bmp: Bitmap? = remember(state.libRevision, songIndex, url, large) {
        if (url.isNotBlank()) {
            state.urlCoverLookup?.invoke(url, large)
        } else if (songIndex >= 0) {
            state.coverLookup?.invoke(songIndex, large)
        } else null
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFF171921))
            .border(0.6.dp, Color(0x28FFFFFF), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0x55FFFFFF),
                modifier = Modifier.fillMaxSize(0.38f),
            )
        }
    }
}

/** 顶部极简标题栏：搜索图标收进右上角，彻底解放底部导航栏。 */
@Composable
fun TopHeaderBar(
    title: String,
    state: AppState,
    extraActionIcon: ImageVector? = null,
    extraActionDesc: String? = null,
    onExtraAction: (() -> Unit)? = null,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Rounded.Equalizer,
                contentDescription = null,
                tint = state.accentColor(),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (extraActionIcon != null && onExtraAction != null) {
                HeaderIconPill(extraActionIcon, extraActionDesc ?: "", state.reduceMotion, onExtraAction)
            }
            HeaderIconPill(Icons.Rounded.Search, "搜索", state.reduceMotion, onSearch)
            Box {
                HeaderIconPill(Icons.Rounded.Settings, "设置与账号", state.reduceMotion, onSettings)
                if (state.accountActive) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 6.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(SuccessMint)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderIconPill(
    icon: ImageVector,
    desc: String,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    GlassSurface(
        shape = CircleShape,
        alphaTop = 0.24f,
        alphaBot = 0.14f,
        modifier = Modifier.size(38.dp).springClickable(reduceMotion, onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = TextPrimary,
            modifier = Modifier.align(Alignment.Center).size(19.dp),
        )
    }
}

/** 悬浮液态玻璃迷你播放条：支持左右滑切歌、上滑或点击展开全屏播放页。 */
@Composable
fun MiniPlayerPill(
    state: AppState,
    actions: AppActions,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    val animX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "miniDragX",
    )
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

    GlassSurface(
        shape = RoundedCornerShape(30.dp),
        alphaTop = 0.62f,
        alphaBot = 0.56f,
        borderAlpha = 1.2f,
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .graphicsLayer { translationX = animX * 0.35f }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, delta -> dragX = (dragX + delta).coerceIn(-140f, 140f) },
                    onDragEnd = {
                        when {
                            dragX < -64f -> actions.onNext()
                            dragX > 64f -> actions.onPrev()
                        }
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -18f) onExpand()
                }
            }
            .clickable(onClick = onExpand),
    ) {
        // 底部极细播放进度线
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(progress)
                .height(1.8.dp)
                .background(state.accentColor().copy(alpha = 0.85f))
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArtImage(
                state = state,
                songIndex = state.currentSongIndex,
                cornerRadius = 11.dp,
                modifier = Modifier.size(42.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.currentTitle,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.currentArtist,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier.size(36.dp).springClickable(state.reduceMotion) { actions.onToggleLike(state.currentSongIndex) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.currentLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "喜欢",
                    tint = if (state.currentLiked) Color(Theme.CORAL) else TextSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Box(
                modifier = Modifier.size(38.dp).springClickable(state.reduceMotion) { actions.onTogglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = TextPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Box(
                modifier = Modifier.size(36.dp).springClickable(state.reduceMotion) { actions.onNext() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "下一首",
                    tint = TextPrimary,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
    }
}

/** 极简 3-Tab 悬浮液态玻璃导航栏（首页 / 专辑架 / 资料库，搜索已收进顶部图标）。 */
@Composable
fun FloatingDock(
    selectedTab: Int,
    accent: Color,
    reduceMotion: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        Triple(0, "首页", Icons.Rounded.Home),
        Triple(1, "专辑架", Icons.Rounded.Album),
        Triple(2, "资料库", Icons.Rounded.LibraryMusic),
    )
    GlassSurface(
        shape = RoundedCornerShape(32.dp),
        alphaTop = 0.68f,
        alphaBot = 0.62f,
        borderAlpha = 1.25f,
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(18.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black.copy(alpha = 0.45f)),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            val slotW = maxWidth / 3f
            val indicatorOffset by animateDpAsState(
                targetValue = slotW * selectedTab,
                animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "dockCapsule",
            )
            // 滑动胶囊高亮
            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(slotW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(27.dp))
                    .background(Color(0x28FFFFFF))
                    .border(0.7.dp, Color(0x40FFFFFF), RoundedCornerShape(27.dp))
            )
            Row(modifier = Modifier.fillMaxSize()) {
                items.forEach { (idx, label, icon) ->
                    val active = idx == selectedTab
                    val tint = if (active) accent else TextSecondary
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .springClickable(reduceMotion) { onSelect(idx) },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedPill(
    options: List<String>,
    selectedIndex: Int,
    accent: Color,
    reduceMotion: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        alphaTop = 0.14f,
        alphaBot = 0.08f,
        modifier = modifier.height(38.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val count = options.size.coerceAtLeast(1)
            val segW = maxWidth / count
            val offset by animateDpAsState(
                targetValue = segW * selectedIndex.coerceIn(0, count - 1),
                animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                label = "segOffset",
            )
            Box(
                Modifier
                    .offset(x = offset)
                    .width(segW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(17.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .border(0.6.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(17.dp))
            )
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { idx, label ->
                    val active = idx == selectedIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(idx) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = if (active) accent else TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiquidSwitch(
    checked: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "swThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) accent else Color(0x36FFFFFF),
        animationSpec = tween(180),
        label = "swTrack",
    )
    Box(
        modifier = modifier
            .width(46.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun PillActionButton(
    text: String,
    primary: Boolean,
    accent: Color,
    onAccent: Color,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (primary) accent else Color(0x22FFFFFF))
            .border(0.7.dp, if (primary) Color.Transparent else Color(0x38FFFFFF), RoundedCornerShape(22.dp))
            .springClickable(reduceMotion, onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) onAccent else TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    accent: Color = TextPrimary,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun SongListRow(
    state: AppState,
    songIndex: Int,
    song: Library.Song,
    isCurrent: Boolean,
    trailingText: String = "",
    onClick: () -> Unit,
    onMore: (() -> Unit)? = null,
    onLike: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) state.accentColor().copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(
            state = state,
            songIndex = songIndex,
            url = song.coverUrl ?: "",
            cornerRadius = 10.dp,
            modifier = Modifier.size(46.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.name,
                color = if (isCurrent) state.accentColor() else TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(song.artist.ifBlank { "未知歌手" })
                    val src = song.sources()
                    if (src.isNotBlank()) append("  ·  ").append(src)
                },
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingText.isNotBlank()) {
            Text(text = trailingText, color = TextTertiary, fontSize = 11.5.sp, modifier = Modifier.padding(end = 6.dp))
        }
        if (onLike != null) {
            Box(
                modifier = Modifier.size(34.dp).clickable(onClick = onLike),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (song.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "喜欢",
                    tint = if (song.liked) Color(Theme.CORAL) else TextTertiary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (onMore != null) {
            Box(
                modifier = Modifier.size(34.dp).clickable(onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "更多",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun RemotePlaylistCard(
    state: AppState,
    rp: RemotePlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.springClickable(state.reduceMotion, onClick)) {
        Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
            CoverArtImage(
                state = state,
                songIndex = -1,
                url = rp.coverUrl ?: "",
                cornerRadius = 16.dp,
                modifier = Modifier.fillMaxWidth().height(112.dp),
            )
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x9908090C))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (rp.platform.originBit == 4) "网易云" else "QQ",
                    color = TextPrimary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = rp.name,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (rp.trackCount > 0) "${rp.trackCount} 首" else rp.creator.ifBlank { "推荐歌单" },
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 底部浮层通用液态玻璃卡片容器。 */
@Composable
fun ModalGlassSheet(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99040507))
            .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            alphaTop = 0.80f,
            alphaBot = 0.72f,
            borderAlpha = 1.25f,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .padding(top = 10.dp)
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0x44FFFFFF))
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (headerAction != null) {
                        headerAction()
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = "完成",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(Color(0x20FFFFFF)))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}

@Composable
fun StatusToastBanner(message: String, modifier: Modifier = Modifier) {
    if (message.isBlank()) return
    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        alphaTop = 0.65f,
        alphaBot = 0.56f,
        modifier = modifier.padding(horizontal = 24.dp),
    ) {
        Text(
            text = message,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun SettingsGroupCard(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = TextTertiary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
            )
        }
        GlassSurface(shape = RoundedCornerShape(20.dp), alphaTop = 0.14f, alphaBot = 0.08f) {
            Column(modifier = Modifier.fillMaxWidth()) { content() }
        }
    }
}

@Composable
fun SettingsRowItem(
    title: String,
    value: String = "",
    subtitle: String? = null,
    valueColor: Color = TextSecondary,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (onClick != null) it.clickable(onClick = onClick) else it }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, color = TextTertiary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            } else if (value.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(text = value, color = valueColor, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showDivider) {
            Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.6.dp).background(Color(0x18FFFFFF)))
        }
    }
}
