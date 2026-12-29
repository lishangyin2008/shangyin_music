package studio.flow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** ShangyinMusic 0.13.0 (路线 B) Compose 根界面。 */
@Composable
fun ShangyinApp(state: AppState, actions: AppActions) {
    val statusPad = WindowInsets.statusBars.asPaddingValues()

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. 真实封面模糊 / 真实色系背景（全程连续，展开收起无黑底闪烁）
        BlurredArtworkBackdrop(state = state)

        // 2. 三个顶级核心页（首页 / 专辑架 / 资料库）
        Crossfade(
            targetState = state.selectedTab,
            animationSpec = tween(if (state.reduceMotion) 0 else 220),
            label = "mainTabCrossfade",
        ) { tab ->
            when (tab) {
                1 -> AlbumShelfScreen(
                    state = state,
                    actions = actions,
                    topPadding = statusPad,
                    onOpenSearch = { state.showSearch = true },
                    onOpenSettings = { state.showSettings = true },
                )
                2 -> LibraryScreen(
                    state = state,
                    actions = actions,
                    topPadding = statusPad,
                    onOpenSearch = { state.showSearch = true },
                    onOpenSettings = { state.showSettings = true },
                )
                else -> HomeScreen(
                    state = state,
                    actions = actions,
                    topPadding = statusPad,
                    onOpenSearch = { state.showSearch = true },
                    onOpenSettings = { state.showSettings = true },
                    onOpenPlayer = { state.playerExpanded = true },
                    onOpenShelf = { state.selectedTab = 1 },
                )
            }
        }

        // 3. 悬浮液态玻璃迷你播放条 + 极简 3-Tab 导航坞（底部渐隐暗幕保证高可读性）
        AnimatedVisibility(
            visible = !state.playerExpanded && !state.showSearch,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to androidx.compose.ui.graphics.Color.Transparent,
                            0.35f to androidx.compose.ui.graphics.Color(0x9906070A),
                            1f to androidx.compose.ui.graphics.Color(0xDF06070A),
                        )
                    )
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniPlayerPill(
                        state = state,
                        actions = actions,
                        onExpand = { state.playerExpanded = true },
                    )
                    FloatingDock(
                        selectedTab = state.selectedTab,
                        accent = state.accentColor(),
                        reduceMotion = state.reduceMotion,
                        onSelect = { state.selectedTab = it },
                    )
                }
            }
        }

        // 4. 全屏展开式播放页（封面 / 独立黑胶唱片 / 歌词）
        AnimatedVisibility(
            visible = state.playerExpanded,
            enter = if (state.reduceMotion) fadeIn(tween(0)) else slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it },
            ) + fadeIn(tween(200)),
            exit = if (state.reduceMotion) fadeOut(tween(0)) else slideOutVertically(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                targetOffsetY = { it },
            ) + fadeOut(tween(180)),
        ) {
            PlayerScreen(
                state = state,
                actions = actions,
                onDismiss = { state.playerExpanded = false },
            )
        }

        // 5. 顶部搜索图标触发的全屏搜索页
        AnimatedVisibility(
            visible = state.showSearch,
            enter = fadeIn(tween(if (state.reduceMotion) 0 else 200)),
            exit = fadeOut(tween(if (state.reduceMotion) 0 else 160)),
        ) {
            SearchOverlay(state = state, actions = actions)
        }

        // 6. 统一液态玻璃底部面板叠层
        if (state.showSettings) SettingsSheet(state, actions)
        if (state.showHomeEditor) HomeEditorSheet(state, actions)
        if (state.showSound) SoundSheet(state, actions)
        if (state.showDownloads) DownloadsSheet(state, actions)
        if (state.showQueue) QueueSheet(state, actions)
        if (state.showQuality) QualityMenuSheet(state, actions)
        if (state.showCalendar) CalendarSheet(state)
        if (state.showImportHub) ImportHubSheet(state, actions)
        if (state.showExtPlaylist) ExtPlaylistSheet(state, actions)
        if (state.showLocalPlaylist) LocalPlaylistSheet(state, actions)
        if (state.showPickPlaylist) PickPlaylistSheet(state, actions)
        if (state.showOnlineAction) OnlineActionSheet(state, actions)
        if (state.showArtist) ArtistSheet(state, actions)

        // 7. 顶部悬浮状态提示胶囊
        AnimatedVisibility(
            visible = state.statusBanner.isNotBlank(),
            enter = fadeIn(tween(180)) + slideInVertically { -it },
            exit = fadeOut(tween(180)) + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusPad.calculateTopPadding() + 10.dp),
        ) {
            StatusToastBanner(message = state.statusBanner)
        }
    }
}
