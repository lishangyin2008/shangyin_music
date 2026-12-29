package studio.flow

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView

/** Java Main.java 宿主与 Jetpack Compose UI 的单行桥接入口。 */
object MainComposeHost {
    @JvmStatic
    fun attach(activity: ComponentActivity, state: AppState, actions: AppActions): ComposeView {
        return ComposeView(activity).apply {
            setContent {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = state.accentColor(),
                        background = Color(0xFF06070A),
                        surface = Color(0xFF11131A),
                        onPrimary = state.onAccentColor(),
                        onBackground = TextPrimary,
                        onSurface = TextPrimary,
                    )
                ) {
                    ShangyinApp(state = state, actions = actions)
                }
            }
        }
    }
}
