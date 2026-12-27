package io.nekohasekai.sfa.compose.component.qr

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import io.nekohasekai.sfa.R
import io.nekohasekai.sfa.compose.glass.*
import io.nekohasekai.sfa.compose.screen.qrscan.QRCodeCropArea
import io.nekohasekai.sfa.compose.screen.qrscan.QRScanResult
import io.nekohasekai.sfa.compose.screen.qrscan.QRScanViewModel
import kotlin.math.max

@Composable
fun QRScanSheet(
    onDismiss: () -> Unit,
    onScanResult: (QRScanResult) -> Unit,
    viewModel: QRScanViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            if (isGranted) {
                hasPermission = true
            } else {
                onDismiss()
            }
        }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(uiState.result) {
        uiState.result?.let(onScanResult)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        GlassFrame { _, theme, _ ->
            val w = layout
            Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.fillMaxWidth().height(w.header).padding(horizontal = w.gutter),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                ) {
                    RoundAction(Glyph.Back, "返回", action = onDismiss)
                    Label("扫描二维码", 18, weight = 600)
                    RoundAction(if (scene.dark) Glyph.Sun else Glyph.Moon, "切换外观", action = theme)
                }
                Column(
                    Modifier
                        .widthIn(max = 772.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = (w.width * .04f).coerceIn(16.dp, 40.dp))
                        .padding(top = 8.dp, bottom = 36.dp),
                ) {
                    Summary(Glyph.Grid, "扫描二维码", if (uiState.useFrontCamera) "前置摄像头" else "后置摄像头")
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(minOf(w.width * .6f, 220.dp))
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color(0xb6172339)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (hasPermission) CameraPreview(Modifier.fillMaxSize(), viewModel, lifecycleOwner, uiState.cropArea)
                        if (uiState.isLoading) CircularProgressIndicator(color = Color.White)
                        if (uiState.qrsMode) {
                            uiState.qrsProgress?.let { (decoded, total) ->
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(.5f)), contentAlignment = Alignment.Center) {
                                    if (total > 0) {
                                        val progress = (decoded.toFloat() / total / 1.2f).coerceIn(0f, .99f)
                                        CircularProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.size(96.dp),
                                            color = Color.White,
                                        )
                                        Label("QRS ${(progress * 100).toInt()}%", 14, Color.White)
                                    }
                                }
                            }
                        }
                    }
                    if (uiState.errorMessage != null) {
                        Caption("无法识别配置或打开相机，请检查权限、切换镜头或重新扫码。")
                        Primary("重新扫码") { viewModel.dismissError() }
                    }
                    GroupTitle("扫码选项")
                    Section {
                        Option("前置摄像头", Glyph.Picture, toggle = uiState.useFrontCamera) { viewModel.toggleFrontCamera(lifecycleOwner) }
                        Rule(50)
                        if (uiState.hasFlash) {
                            Option("手电筒", Glyph.Smart, toggle = uiState.torchEnabled) { viewModel.toggleTorch() }
                        } else {
                            PairLine("手电筒", "当前镜头不可用")
                        }
                        Rule(50)
                        if (uiState.vendorAnalyzerAvailable) {
                            Option("ML Kit 分析器", Glyph.Tools, toggle = uiState.useVendorAnalyzer) { viewModel.toggleVendorAnalyzer() }
                        } else {
                            PairLine("二维码分析器", "ZXing")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(
    modifier: Modifier = Modifier,
    viewModel: QRScanViewModel,
    lifecycleOwner: LifecycleOwner,
    cropArea: QRCodeCropArea?,
) {
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    previewStreamState.observe(lifecycleOwner) { state ->
                        if (state == PreviewView.StreamState.STREAMING) {
                            viewModel.onPreviewStreamStateChanged(true)
                        }
                    }
                    viewModel.startCamera(lifecycleOwner, this)
                }
            },
            onRelease = { view ->
                view.previewStreamState.removeObservers(lifecycleOwner)
                viewModel.stopCamera()
            },
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val rect = cropArea?.let { mapCropAreaToPreview(it, size.width, size.height) } ?: return@Canvas
            drawRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

private fun mapCropAreaToPreview(
    area: QRCodeCropArea,
    viewWidth: Float,
    viewHeight: Float,
): Rect? {
    if (viewWidth <= 0f || viewHeight <= 0f) return null

    val rotation = ((area.rotationDegrees % 360) + 360) % 360
    var rotLeft = area.left.toFloat()
    var rotTop = area.top.toFloat()
    var rotRight = area.right.toFloat()
    var rotBottom = area.bottom.toFloat()
    var imageWidth = area.imageWidth.toFloat()
    var imageHeight = area.imageHeight.toFloat()
    when (rotation) {
        90 -> {
            rotLeft = (area.imageHeight - area.bottom).toFloat()
            rotTop = area.left.toFloat()
            rotRight = (area.imageHeight - area.top).toFloat()
            rotBottom = area.right.toFloat()
            imageWidth = area.imageHeight.toFloat()
            imageHeight = area.imageWidth.toFloat()
        }

        180 -> {
            rotLeft = (area.imageWidth - area.right).toFloat()
            rotTop = (area.imageHeight - area.bottom).toFloat()
            rotRight = (area.imageWidth - area.left).toFloat()
            rotBottom = (area.imageHeight - area.top).toFloat()
        }

        270 -> {
            rotLeft = area.top.toFloat()
            rotTop = (area.imageWidth - area.right).toFloat()
            rotRight = area.bottom.toFloat()
            rotBottom = (area.imageWidth - area.left).toFloat()
            imageWidth = area.imageHeight.toFloat()
            imageHeight = area.imageWidth.toFloat()
        }
    }

    if (imageWidth <= 0f || imageHeight <= 0f) return null

    val scale = max(viewWidth / imageWidth, viewHeight / imageHeight)
    val dx = (viewWidth - imageWidth * scale) / 2f
    val dy = (viewHeight - imageHeight * scale) / 2f

    val left = rotLeft * scale + dx
    val top = rotTop * scale + dy
    val right = rotRight * scale + dx
    val bottom = rotBottom * scale + dy

    val clampedLeft = left.coerceIn(0f, viewWidth)
    val clampedTop = top.coerceIn(0f, viewHeight)
    val clampedRight = right.coerceIn(0f, viewWidth)
    val clampedBottom = bottom.coerceIn(0f, viewHeight)

    if (clampedRight - clampedLeft < 4f || clampedBottom - clampedTop < 4f) return null

    return Rect(clampedLeft, clampedTop, clampedRight, clampedBottom)
}
