package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val accentTheme: String = "AZURE",
    val dynamicArtworkTint: Boolean = true,
    val defaultFormat: String = "M4A",
    val defaultPreset: String = "MUSIC",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "displayName" to displayName.trim().ifEmpty { "Studio Creator" }.take(100),
        "accentTheme" to accentTheme.trim().ifEmpty { "AZURE" }.take(32),
        "dynamicArtworkTint" to dynamicArtworkTint,
        "defaultFormat" to defaultFormat.trim().ifEmpty { "M4A" }.take(16),
        "defaultPreset" to defaultPreset.trim().ifEmpty { "MUSIC" }.take(32),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "displayName" to displayName.trim().ifEmpty { "Studio Creator" }.take(100),
        "accentTheme" to accentTheme.trim().ifEmpty { "AZURE" }.take(32),
        "dynamicArtworkTint" to dynamicArtworkTint,
        "defaultFormat" to defaultFormat.trim().ifEmpty { "M4A" }.take(16),
        "defaultPreset" to defaultPreset.trim().ifEmpty { "MUSIC" }.take(32),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val collectionName: String = "",
    val format: String = "m4a",
    val bitrateKbps: Long = 0L,
    val sampleRateHz: Long = 44100L,
    val channels: Long = 2L,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val favorite: Boolean = false,
    val smartTags: List<String> = emptyList(),
    val aiSummary: String = "",
    val transcriptText: String = "",
    val lyricsText: String = "",
    val outputFileName: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().ifEmpty { "Untitled Track" }.take(160),
        "artist" to artist.trim().take(120),
        "album" to album.trim().take(120),
        "genre" to genre.trim().take(80),
        "collectionName" to collectionName.trim().take(80),
        "format" to format.trim().ifEmpty { "m4a" }.take(16),
        "bitrateKbps" to bitrateKbps.coerceIn(0L, 10000L),
        "sampleRateHz" to sampleRateHz.coerceIn(0L, 384000L),
        "channels" to channels.coerceIn(0L, 16L),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
        "favorite" to favorite,
        "smartTags" to smartTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12),
        "aiSummary" to aiSummary.take(4000),
        "transcriptText" to transcriptText.take(30000),
        "lyricsText" to lyricsText.take(30000),
        "outputFileName" to outputFileName.take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "title" to title.trim().ifEmpty { "Untitled Track" }.take(160),
        "artist" to artist.trim().take(120),
        "album" to album.trim().take(120),
        "genre" to genre.trim().take(80),
        "collectionName" to collectionName.trim().take(80),
        "format" to format.trim().ifEmpty { "m4a" }.take(16),
        "bitrateKbps" to bitrateKbps.coerceIn(0L, 10000L),
        "sampleRateHz" to sampleRateHz.coerceIn(0L, 384000L),
        "channels" to channels.coerceIn(0L, 16L),
        "durationMs" to durationMs.coerceAtLeast(0L),
        "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
        "favorite" to favorite,
        "smartTags" to smartTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12),
        "aiSummary" to aiSummary.take(4000),
        "transcriptText" to transcriptText.take(30000),
        "lyricsText" to lyricsText.take(30000),
        "outputFileName" to outputFileName.take(200),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudPlaylist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val accentHex: String = "#007AFF",
    val trackSyncIds: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().ifEmpty { "Untitled Playlist" }.take(100),
        "description" to description.trim().take(400),
        "accentHex" to accentHex.trim().ifEmpty { "#007AFF" }.take(16),
        "trackSyncIds" to trackSyncIds.map { sanitizeFirestoreId(it) }.distinct().take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().ifEmpty { "Untitled Playlist" }.take(100),
        "description" to description.trim().take(400),
        "accentHex" to accentHex.trim().ifEmpty { "#007AFF" }.take(16),
        "trackSyncIds" to trackSyncIds.map { sanitizeFirestoreId(it) }.distinct().take(200),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudBookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackSyncId: String = "",
    val positionMs: Long = 0L,
    val label: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "trackSyncId" to sanitizeFirestoreId(trackSyncId),
        "positionMs" to positionMs.coerceAtLeast(0L),
        "label" to label.trim().take(160),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "trackSyncId" to sanitizeFirestoreId(trackSyncId),
        "positionMs" to positionMs.coerceAtLeast(0L),
        "label" to label.trim().take(160),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudCoverThumbnail(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackSyncId: String = "",
    val mimeType: String = "image/jpeg",
    val width: Long = 256L,
    val height: Long = 256L,
    val thumbnailBase64: String = "",
    val sourceHash: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "trackSyncId" to sanitizeFirestoreId(trackSyncId),
        "mimeType" to if (mimeType == "image/webp") "image/webp" else "image/jpeg",
        "width" to width.coerceIn(1L, 512L),
        "height" to height.coerceIn(1L, 512L),
        "thumbnailBase64" to thumbnailBase64.take(CoverThumbnailCodec.MAX_BASE64_LENGTH),
        "sourceHash" to sourceHash.trim().take(128),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "mimeType" to if (mimeType == "image/webp") "image/webp" else "image/jpeg",
        "width" to width.coerceIn(1L, 512L),
        "height" to height.coerceIn(1L, 512L),
        "thumbnailBase64" to thumbnailBase64.take(CoverThumbnailCodec.MAX_BASE64_LENGTH),
        "sourceHash" to sourceHash.trim().take(128),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun sanitizeFirestoreId(raw: String): String {
    val clean = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
    return clean.ifEmpty { "item_default" }
}
