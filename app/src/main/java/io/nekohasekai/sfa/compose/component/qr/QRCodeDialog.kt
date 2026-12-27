package io.nekohasekai.sfa.compose.component.qr

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource

@Composable
fun QRCodeDialog(
    bitmap: Bitmap,
    onDismiss: () -> Unit,
) {
    io.nekohasekai.sfa.compose.glass.DetailDialog(
        onDismissRequest = onDismiss,
        title = {
            io.nekohasekai.sfa.compose.glass
                .Label("二维码", 18, weight = 600)
        },
        confirmButton = {
            io.nekohasekai.sfa.compose.glass
                .Pill("关闭", onDismiss)
        },
        text = {
            Image(
                bitmap.asImageBitmap(),
                stringResource(io.nekohasekai.sfa.R.string.content_description_qr_code),
                Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true).background(androidx.compose.ui.graphics.Color.White),
            )
        },
    )
}
