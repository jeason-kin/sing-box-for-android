package io.nekohasekai.sfa.compose.glass

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.nekohasekai.sfa.R
import kotlinx.coroutines.*
import java.io.File

internal val walls =
    listOf(R.drawable.kin_wall_0, R.drawable.kin_wall_1, R.drawable.kin_wall_2, R.drawable.kin_wall_3, R.drawable.kin_wall_4)
internal val wallNames = listOf("雪山", "浅海", "雾林", "霞光", "流光", "自定义")

internal data class Paper(
    val id: Int = 0,
    val x: Float = .5f,
    val y: Float = .5f,
    val zoom: Float = 1f,
    val blur: Float = 0f,
    val photo: Bitmap? = null,
) {
    val custom get() = id == 5 && photo != null
}

internal fun Context.prefs() = getSharedPreferences("kinroute.display", Context.MODE_PRIVATE)

private val Context.file get() = File(noBackupFilesDir, "kinroute-wallpaper.jpg")

internal suspend fun Context.readPaper() =
    withContext(Dispatchers.IO) {
        val image = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        with(prefs()) {
            Paper(
                getInt("wall", 0).takeIf { it in walls.indices || (it == 5 && image != null) } ?: 0,
                getFloat("x", .5f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: .5f,
                getFloat("y", .5f).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: .5f,
                getFloat("zoom", 1f).takeIf { it.isFinite() }?.coerceIn(1f, 2.5f) ?: 1f,
                getFloat("blur", 0f).takeIf { it.isFinite() }?.coerceIn(0f, 14f) ?: 0f,
                image,
            )
        }
    }

private suspend fun Context.save(
    paper: Paper,
    original: Paper,
) = withContext(Dispatchers.IO) {
    if (paper.photo !== original.photo) {
        if (paper.photo == null) {
            file.delete()
        } else {
            val temp = File.createTempFile("scene", ".jpg", noBackupFilesDir)
            try {
                temp.outputStream().use { check(paper.photo.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
                check(temp.renameTo(file))
            } finally {
                temp.delete()
            }
        }
    }
    prefs().edit {
        putInt("wall", paper.id)
        putFloat("x", paper.x)
        putFloat("y", paper.y)
        putFloat("zoom", paper.zoom)
        putFloat("blur", paper.blur)
    }
}

private suspend fun Context.loadPhoto(uri: Uri) =
    withContext(Dispatchers.IO) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            android.graphics.ImageDecoder.decodeBitmap(
                android.graphics.ImageDecoder.createSource(contentResolver, uri),
            ) { decoder, info, _ ->
                decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val ratio = (2560f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
                decoder.setTargetSize((info.size.width * ratio).toInt(), (info.size.height * ratio).toInt())
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            while (maxOf(options.outHeight, options.outWidth) / options.inSampleSize.coerceAtLeast(1) > 2560) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            options.inJustDecodeBounds = false
            contentResolver.openInputStream(uri).use { requireNotNull(BitmapFactory.decodeStream(it, null, options)) }
        }
    }

@Composable
internal fun WallpaperEditor(
    original: Paper,
    preview: (Paper) -> Unit,
    close: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bg = scene
    val paper = bg.paper
    val latest by rememberUpdatedState(paper)
    var error by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    val pick =
        rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    pending = true
                    try {
                        preview(Paper(5, blur = paper.blur, photo = context.loadPhoto(uri)))
                        error = ""
                    } catch (_: Exception) {
                        error = "无法打开图片，请改用 JPG、PNG 或 WebP。"
                    } finally {
                        pending = false
                    }
                }
            }
        }

    fun choose() = pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    val w = layout
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(500, easing = panelCurve)) }
    BoxWithConstraints(
        Modifier.fillMaxSize().safeDrawingPadding().padding(
            horizontal = if (w.split) w.gutter else 10.dp,
            vertical =
                if (w.tiny) {
                    6.dp
                } else if (w.tablet) {
                    24.dp
                } else {
                    12.dp
                },
        ),
    ) {
        val panelWidth = minOf(maxWidth, if (w.tablet) 440.dp else maxWidth)
        Box(
            Modifier.fillMaxSize().pointerInput(bg.photo, paper.zoom, bg.viewport) {
                if (paper.custom) {
                    detectDragGestures { _, delta ->
                        val dx = bg.photo.width * bg.scale - bg.viewport.width * (if (w.tablet) 1.08f else 1.04f)
                        val dy = bg.photo.height * bg.scale - bg.viewport.height * (if (w.tablet) 1.08f else 1.06f)
                        val p = latest
                        preview(
                            p.copy(
                                x = if (dx > 1) (p.x - delta.x / dx).coerceIn(0f, 1f) else p.x,
                                y = if (dy > 1) (p.y - delta.y / dy).coerceIn(0f, 1f) else p.y,
                            ),
                        )
                    }
                }
            },
            contentAlignment = if (w.split) Alignment.BottomStart else Alignment.TopCenter,
        ) {
            if (paper.custom) {
                Label(
                    "拖动照片调整取景",
                    13,
                    Color.White,
                    modifier =
                        Modifier
                            .padding(12.dp)
                            .background(Color(0x7a071b33), CircleShape)
                            .padding(12.dp, 7.dp),
                )
            }
        }
        Glass(
            Modifier
                .align(
                    if (w.split) {
                        Alignment.CenterEnd
                    } else if (w.tiny) {
                        Alignment.Center
                    } else {
                        Alignment.BottomCenter
                    },
                ).width(panelWidth)
                .heightIn(max = if (w.tiny) maxHeight else w.height * .77f)
                .graphicsLayer {
                    if (w.split) {
                        translationX = (1 - enter.value) * size.width * 1.1f
                    } else {
                        translationY = (1 - enter.value) * size.height
                    }
                }.pointerInput(Unit) { awaitPointerEventScope { while (true)awaitPointerEvent() } },
            34.dp,
            Finish.Paper,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(if (w.tablet) 22.dp else 17.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    RoundAction(Glyph.Close, "取消", 35) { close(false) }
                    Label("更换背景", 19, weight = 600)
                    Label("还原", 14, bg.blue, 600, Modifier.tap { preview(Paper(photo = paper.photo)) })
                }
                Row(Modifier.padding(vertical = 17.dp), Arrangement.spacedBy(9.dp)) {
                    walls.forEachIndexed { i, res ->
                        val current = paper.id == i
                        Column(
                            Modifier.weight(1f).tap { preview(paper.copy(id = i)) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val shape = RoundedCornerShape(17.dp)
                            Box {
                                Image(
                                    painterResource(res),
                                    null,
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(.59f)
                                        .clip(shape)
                                        .border(if (current) 2.dp else 1.dp, if (current) bg.blue else bg.edge, shape),
                                    contentScale = ContentScale.Crop,
                                )
                                if (current) {
                                    Mark(
                                        Glyph.Check,
                                        19,
                                        Color.White,
                                        2.5f,
                                        Modifier.align(Alignment.BottomEnd).padding(5.dp).background(bg.blue, CircleShape),
                                    )
                                }
                            }
                            Label(wallNames[i], 12, if (current) bg.blue else bg.ink, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
                Rule()
                Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (paper.photo !=
                        null
                    ) {
                        Image(
                            paper.photo.asImageBitmap(),
                            null,
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Mark(Glyph.Picture, 24, bg.blue)
                    }
                    Column(Modifier.weight(1f).tap { if (paper.photo == null) choose() else preview(paper.copy(id = 5)) }) {
                        Label(if (paper.photo == null) "从相册选择" else "我的照片")
                        Label("照片只在本机处理", 12, bg.sub)
                    }
                    if (paper.photo != null) {
                        Label("更换", 14, bg.blue, modifier = Modifier.tap { choose() })
                        Mark(
                            Glyph.Trash,
                            20,
                            bg.sub,
                            modifier =
                                Modifier.tap("删除照片") {
                                    preview(paper.copy(id = if (paper.custom) 0 else paper.id, photo = null, zoom = 1f, x = .5f, y = .5f))
                                },
                        )
                    } else {
                        Mark(Glyph.Next, 17, modifier = Modifier.tap("从相册选择") { choose() })
                    }
                }
                if (paper.custom) Range("缩放", paper.zoom, 1f..2.5f, "${(paper.zoom * 100).toInt()}%") { preview(paper.copy(zoom = it)) }
                Range(
                    "模糊",
                    paper.blur,
                    0f..14f,
                    if (paper.blur ==
                        0f
                    ) {
                        "无"
                    } else {
                        "${paper.blur.toInt()} px"
                    },
                ) { preview(paper.copy(blur = it.toInt().toFloat())) }
                if (error.isNotEmpty()) Label(error, 13)
                Primary(if (pending) "载入中…" else "应用背景", height = 48) {
                    if (!pending) {
                        scope.launch {
                            pending = true
                            try {
                                context.save(paper, original)
                                close(true)
                            } catch (_: Exception) {
                                error = "背景保存失败"
                                pending = false
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Range(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    text: String,
    change: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(title, 14)
        Slider(value, change, Modifier.weight(1f), valueRange = range)
        Label(text, 13, scene.sub, modifier = Modifier.width(45.dp))
    }
}

@Composable
internal fun Rule(left: Int = 0) =
    Box(
        Modifier
            .padding(start = left.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(scene.line),
    )
