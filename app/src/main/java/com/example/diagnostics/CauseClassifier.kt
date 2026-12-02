package com.example.diagnostics

import android.media.MediaCodec
import android.system.ErrnoException
import android.system.OsConstants
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class CauseClassification(
    val cause: ErrorCause,
    val reason: String
)

object CauseClassifier {

    fun classify(
        throwable: Throwable?,
        operationTag: String,
        message: String,
        isOnline: Boolean,
        freeStorageBytes: Long
    ): CauseClassification {
        val causes = if (throwable != null) {
            generateSequence(throwable) { it.cause }.take(12).toList()
        } else {
            emptyList()
        }
        val classNames = causes.map { it::class.java.name }
        val combinedText = buildString {
            append(operationTag.lowercase())
            append(' ')
            append(message.lowercase())
            causes.forEach { t ->
                append(' ')
                append(t::class.java.simpleName.lowercase())
                append(' ')
                append(t.message?.lowercase().orEmpty())
            }
        }
        val topStackPackages = causes
            .flatMap { it.stackTrace.take(8).toList() }
            .joinToString(" ") { it.className.lowercase() }

        // 1. Network causes
        if (causes.any {
                it is UnknownHostException ||
                    it is SocketTimeoutException ||
                    it is ConnectException ||
                    it is SocketException ||
                    it is SSLException
            } ||
            (!isOnline && isNetworkOperation(operationTag, combinedText)) ||
            combinedText.contains("timed out") ||
            combinedText.contains("timeout") ||
            combinedText.contains("unable to resolve host") ||
            combinedText.contains("network error") ||
            combinedText.contains("no internet") ||
            combinedText.contains("connection reset") ||
            combinedText.contains("offline")
        ) {
            val detail = if (!isOnline) {
                "Device reported offline connectivity during a network-dependent operation."
            } else {
                "Socket, DNS, TLS, or request timeout occurred on the network connection."
            }
            return CauseClassification(ErrorCause.NETWORK, detail)
        }

        // 2. Third-Party Service causes (Firebase Auth/Firestore/AI/AppCheck, Credential Manager, Google Play Services)
        if (classNames.any {
                it.startsWith("com.google.firebase.") ||
                    it.startsWith("com.google.android.gms.") ||
                    it.startsWith("androidx.credentials.") ||
                    it.startsWith("com.google.android.libraries.identity.")
            } ||
            operationTag.startsWith("ai_") ||
            operationTag.startsWith("cloud_") ||
            operationTag.startsWith("auth_") ||
            topStackPackages.contains("com.google.firebase.") ||
            topStackPackages.contains("com.google.android.gms.") ||
            combinedText.contains("firestore") ||
            combinedText.contains("gemini") ||
            combinedText.contains("app check") ||
            combinedText.contains("credential") ||
            combinedText.contains("permission_denied") ||
            combinedText.contains("quota") ||
            combinedText.contains("http 4") ||
            combinedText.contains("http 5")
        ) {
            return CauseClassification(
                cause = ErrorCause.THIRD_PARTY_SERVICE,
                reason = "Failure originated from an external cloud, AI, or identity service SDK."
            )
        }

        // 3. Device causes (Codecs, hardware mic/audio, storage space, OS permissions, OOM)
        val hasEnospc = causes.any { it is ErrnoException && it.errno == OsConstants.ENOSPC } ||
            combinedText.contains("enospc") ||
            combinedText.contains("no space left") ||
            combinedText.contains("not enough storage") ||
            (freeStorageBytes in 0L until 32L * 1024L * 1024L && combinedText.contains("write"))

        if (hasEnospc) {
            return CauseClassification(
                cause = ErrorCause.DEVICE,
                reason = "Device storage was too low to write or stage audio output."
            )
        }

        if (causes.any { it is OutOfMemoryError } || combinedText.contains("out of memory")) {
            return CauseClassification(
                cause = ErrorCause.DEVICE,
                reason = "Device memory limit was exceeded while processing media buffers."
            )
        }

        if (causes.any { it is SecurityException } ||
            combinedText.contains("permission denied") ||
            combinedText.contains("permission has expired") ||
            combinedText.contains("record_audio")
        ) {
            return CauseClassification(
                cause = ErrorCause.DEVICE,
                reason = "Android OS runtime permission or media URI access grant was unavailable."
            )
        }

        if (causes.any { it is MediaCodec.CodecException } ||
            topStackPackages.contains("android.media.") ||
            combinedText.contains("mediacodec") ||
            combinedText.contains("mediamuxer") ||
            combinedText.contains("mediaextractor") ||
            combinedText.contains("audiorecord") ||
            combinedText.contains("mediaplayer") ||
            combinedText.contains("encoder") ||
            combinedText.contains("decoder") ||
            combinedText.contains("hardware") ||
            combinedText.contains("unsupported format")
        ) {
            return CauseClassification(
                cause = ErrorCause.DEVICE,
                reason = "Device media codec, audio hardware, or platform media framework rejected the stream."
            )
        }

        // 4. App causes (internal state, parsing, SQL, assertions, or app package frames)
        if (causes.any {
                it is NullPointerException ||
                    it is IllegalArgumentException ||
                    it is IllegalStateException ||
                    it is IndexOutOfBoundsException ||
                    it is UnsupportedOperationException ||
                    it is ClassCastException ||
                    it.javaClass.name.contains("SQLite", ignoreCase = true) ||
                    it.javaClass.name.contains("JSONException", ignoreCase = true)
            } ||
            topStackPackages.contains("com.example.") ||
            causes.any { it is IOException }
        ) {
            return CauseClassification(
                cause = ErrorCause.APP,
                reason = "Application logic, state validation, parsing, or local storage handling encountered an exception."
            )
        }

        return CauseClassification(
            cause = ErrorCause.UNKNOWN,
            reason = "Insufficient fault signature to attribute cleanly to app, device, network, or service."
        )
    }

    private fun isNetworkOperation(tag: String, combinedText: String): Boolean {
        return tag.startsWith("ai_") ||
            tag.startsWith("cloud_") ||
            tag.startsWith("auth_") ||
            tag.contains("wifi") ||
            combinedText.contains("sync") ||
            combinedText.contains("upload")
    }
}
