package studio.flow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

// Store only a bounded thumbnail, never a photo URI, EXIF data or account credential.
private fun avatarThumbnail(context: Context, uri: Uri): Bitmap {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val scale = minOf(1f, 768f / maxOf(w, h))
        decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val side = minOf(bitmap.width, bitmap.height)
    val crop = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    return if (side > 384) Bitmap.createScaledBitmap(crop, 384, 384, true) else crop
}

@Composable
private fun Avatar(bitmap: Bitmap?, modifier: Modifier = Modifier) {
    Box(modifier.size(72.dp).clip(CircleShape).background(Color(0x18FFFFFF))
        .border(1.dp, Color(0x55FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        if (bitmap == null) Icon(Icons.Rounded.Person, null, tint = TextSecondary, modifier = Modifier.size(34.dp))
        else Image(bitmap.asImageBitmap(), "头像", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun LocalProfile(state: AppState, subtitle: String) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("local_profile", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(prefs.getString("name", "").orEmpty()) }
    var portrait by remember { mutableStateOf<Bitmap?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(prefs) {
        portrait = withContext(Dispatchers.IO) {
            runCatching {
                val raw = Base64.decode(prefs.getString("avatar", "").orEmpty(), Base64.NO_WRAP)
                if (raw.isEmpty()) null else BitmapFactory.decodeByteArray(raw, 0, raw.size)
            }.getOrNull()
        }
        loaded = true
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            error = ""
            val result = withContext(Dispatchers.IO) { runCatching { avatarThumbnail(context, uri) } }
            result.onSuccess { photo = it }.onFailure { error = "无法读取图片，请换一张重试" }
            busy = false
        }
    }
    Column(Modifier.fillMaxWidth().clickable(enabled = loaded, onClickLabel = "编辑个人资料") {
        draft = name
        photo = portrait
        error = ""
        editing = true
    }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(portrait)
        Spacer(Modifier.height(10.dp))
        Text(name.ifBlank { "设置头像和昵称" }, color = TextPrimary, fontSize = 21.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
    if (editing) AlertDialog(
        onDismissRequest = { if (!busy) editing = false },
        title = { Text("编辑个人资料") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(photo, Modifier.clickable(enabled = !busy) { picker.launch("image/*") })
                Row {
                    TextButton(enabled = !busy, onClick = { picker.launch("image/*") }) { Text("选择照片") }
                    if (photo != null) TextButton(enabled = !busy, onClick = { photo = null }) { Text("移除") }
                }
                OutlinedTextField(draft, { if (it.length <= 24) draft = it }, singleLine = true,
                    label = { Text("昵称") }, enabled = !busy)
                Text(error.ifBlank { if (busy) "处理中…" else "仅保存在本机" },
                    color = if (error.isEmpty()) TextSecondary else DangerRed, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && draft.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val encoded = photo?.let {
                                val stream = ByteArrayOutputStream()
                                check(it.compress(Bitmap.CompressFormat.PNG, 100, stream))
                                Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                            }
                            prefs.edit().putString("name", draft.trim()).putString("avatar", encoded).commit()
                        }.getOrDefault(false)
                    }
                    busy = false
                    if (saved) {
                        name = draft.trim()
                        portrait = photo
                        editing = false
                    } else error = "保存失败，请检查可用空间"
                }
            }) { Text("保存", color = if (!busy && draft.isNotBlank()) state.accentColor() else TextTertiary) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { editing = false }) { Text("取消") } },
    )
}
