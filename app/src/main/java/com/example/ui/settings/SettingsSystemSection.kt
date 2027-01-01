package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.engine.CapabilityProber
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun SettingsCodecsCard() {
    val c = Studio.colors
    val probe = remember { CapabilityProber.probe() }
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("ON-DEVICE HARDWARE CODECS"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }

            CodecRow("Original Stream Copy", "Lossless Demux")
            Hairline()
            CodecRow("PCM WAV Engine", "16-bit RIFF/WAVE")
            Hairline()
            CodecRow("M4A / AAC Encoder", if (probe.hasAac) "Hardware Accelerated" else "Software Fallback")
            Hairline()
            CodecRow("MP3 Output", if (probe.hasMp3) "Native Encoder" else "M4A / AAC Fallback")
            Hairline()
            CodecRow("FLAC Output", if (probe.hasFlac) "Native Lossless Stream" else "M4A / AAC Fallback")
            Hairline()
            CodecRow("OGG / Opus Output", if (probe.hasOpus) "Available (API 29+)" else "M4A / AAC Fallback")
            Hairline()
            CodecRow(
                "System Audio Codecs",
                "${probe.hardwareEncoderCount} HW • ${probe.softwareEncoderCount} SW Encoders • ${probe.decoderCount} Decoders"
            )
        }
    }
}

@Composable
internal fun SettingsPrivacyCard() {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("PRIVACY & SECURITY"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            }

            PrivacyPoint("On-Device Media Extraction", "Video decoding, trimming, mixing, and audiograms run locally")
            Hairline()
            PrivacyPoint("Optional Cloud Sync & AI Assist", "Gemini AI analysis and Firestore sync run only when you tap them")
            Hairline()
            PrivacyPoint("Non-Destructive Source Handling", "Original videos remain untouched")
        }
    }
}

@Composable
private fun CodecRow(name: String, status: String) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = StudioType.body,
            color = c.label,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Text(
            text = status,
            style = StudioType.footnote,
            color = c.accent,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PrivacyPoint(title: String, subtitle: String) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StudioType.body, color = c.label)
            Text(text = subtitle, style = StudioType.footnote, color = c.labelSecondary)
        }
    }
}
