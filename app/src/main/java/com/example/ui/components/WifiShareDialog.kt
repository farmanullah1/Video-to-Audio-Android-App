package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.util.QrCodeEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiShareDialog(
    record: AudioEntity,
    shareUrl: String,
    qrUrl: String = shareUrl,
    pin: String = "",
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copied by remember { mutableStateOf(false) }
    val qrMatrix = remember(qrUrl) { QrCodeEncoder.encode(qrUrl) }

    DisposableEffect(Unit) {
        onDispose { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (com.example.ui.theme.LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Local Wi-Fi Transfer", style = StudioType.title, color = c.label)
                    Text(text = "Scan QR or open link on the same Wi-Fi", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            if (qrMatrix != null) {
                Box(
                    modifier = Modifier
                        .size(184.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .border(0.75.dp, c.separator, RoundedCornerShape(18.dp))
                        .padding(14.dp)
                        .testTag("wifi_qr_code"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(156.dp)) {
                        val gridSize = qrMatrix.size
                        val cellPx = size.width / gridSize.toFloat()
                        for (y in 0 until gridSize) {
                            for (x in 0 until gridSize) {
                                if (qrMatrix[y][x]) {
                                    drawRect(
                                        color = Color.Black,
                                        topLeft = Offset(x * cellPx, y * cellPx),
                                        size = Size(cellPx + 0.5f, cellPx + 0.5f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "TRANSFER ACTIVE FOR", style = StudioType.sectionLabel, color = c.labelSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = record.title,
                    style = StudioType.headline,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
            }

            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "OPEN IN BROWSER",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    Text(
                        text = shareUrl,
                        style = StudioType.mono,
                        fontSize = 15.sp,
                        color = c.accent,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    if (pin.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.accentSoft)
                                .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("wifi_share_pin"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "PIN",
                                style = StudioType.sectionLabel,
                                color = c.labelSecondary
                            )
                            Text(
                                text = pin,
                                style = StudioType.mono,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                        }
                    }
                    Text(
                        text = "QR link unlocks automatically. Manual URL prompts for the 4-digit PIN (auto-closes after 5 min idle).",
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(Studio.pill)
                    .background(if (copied) c.success else c.accent)
                    .clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Share URL", qrUrl))
                        copied = true
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = null,
                    tint = if (copied) Color.White else Studio.onAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (copied) "Copied Link" else "Copy Download Link",
                    style = StudioType.headline,
                    color = if (copied) Color.White else Studio.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
