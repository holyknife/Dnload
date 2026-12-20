package com.junkfood.seal.util

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.PreferenceUtil.updateString
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.net.URI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

const val DNLOAD_SETUP_COMPLETED = "dnload_setup_completed"
const val DNLOAD_FOLDER_URI = "dnload_folder_uri"
const val DNLOAD_FOLDER_NAME = "dnload_folder_name"
const val DNLOAD_NOTIFICATION_PROMPTED = "dnload_notification_prompted"
const val DNLOAD_LAST_MEDIA_MODE = "dnload_last_media_mode"
const val DNLOAD_LAST_VIDEO_CONTAINER = "dnload_last_video_container"
const val DNLOAD_LAST_VIDEO_HEIGHT = "dnload_last_video_height"
const val DNLOAD_LAST_AUDIO_FORMAT = "dnload_last_audio_format"
const val DNLOAD_HISTORY_RECORDS = "dnload_history_records_v1"

sealed interface UrlValidationResult {
    data object Empty : UrlValidationResult

    data class Valid(val url: String) : UrlValidationResult

    data class Invalid(val message: String) : UrlValidationResult

    data class MultipleUrls(val count: Int, val message: String) : UrlValidationResult
}

object UrlValidator {
    private val urlRegex =
        Regex(
            """https?://[^\s"'<>]+""",
            setOf(RegexOption.IGNORE_CASE),
        )

    fun validateInput(raw: String): UrlValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return UrlValidationResult.Empty

        val matches =
            urlRegex
                .findAll(trimmed)
                .map { it.value.trimEnd('.', ',', ';', ')', ']') }
                .filter { isValidHttpUrl(it) }
                .distinct()
                .toList()

        return when {
            matches.isEmpty() ->
                UrlValidationResult.Invalid("Enter a valid http or https link.")
            matches.size > 1 ->
                UrlValidationResult.MultipleUrls(
                    count = matches.size,
                    message = "Multiple links detected. Please enter one link at a time.",
                )
            else -> UrlValidationResult.Valid(matches.first())
        }
    }

    private fun isValidHttpUrl(candidate: String): Boolean {
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host
            (scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    fun extractDomain(url: String?, fallbackDomain: String? = null): String {
        if (!fallbackDomain.isNullOrBlank()) return fallbackDomain.removePrefix("www.")
        if (url.isNullOrBlank()) return ""
        return try {
            URI(url).host?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            ""
        }
    }
}

object FilenameSanitizer {
    private val reservedCharsRegex = Regex("""[/\\:*?"<>|\u0000-\u001F\u007F]""")
    private val multipleSpacesRegex = Regex("""\s+""")
    private val knownExtensions =
        setOf("mp4", "mkv", "webm", "mov", "mp3", "m4a", "opus", "ogg", "flac", "wav", "aac")

    /**
     * Preserves safe Unicode characters including Devanagari/Nepali while removing path separators,
     * control characters, path traversal, and duplicate extensions.
     */
    fun sanitizeBaseName(
        customInput: String,
        fallbackTitle: String,
        targetExtension: String,
    ): String {
        val raw = customInput.trim().ifEmpty { fallbackTitle.trim() }.ifEmpty { "download" }
        var cleaned =
            raw.replace(reservedCharsRegex, " ")
                .replace("..", " ")
                .replace(multipleSpacesRegex, " ")
                .trim()
                .trim('.')
                .trim()

        val extClean = targetExtension.trim().trimStart('.').lowercase()
        if (extClean.isNotEmpty() && cleaned.lowercase().endsWith(".$extClean")) {
            cleaned = cleaned.dropLast(extClean.length + 1).trim().trim('.').trim()
        } else {
            val dotIndex = cleaned.lastIndexOf('.')
            if (dotIndex > 0) {
                val trailingExt = cleaned.substring(dotIndex + 1).lowercase()
                if (trailingExt in knownExtensions && trailingExt == extClean) {
                    cleaned = cleaned.substring(0, dotIndex).trim().trim('.').trim()
                }
            }
        }

        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            cleaned = "download"
        }

        return truncateUtf8Safely(cleaned, maxBytes = 180)
    }

    private fun truncateUtf8Safely(input: String, maxBytes: Int): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxBytes) return input
        val builder = StringBuilder()
        var currentBytes = 0
        var i = 0
        while (i < input.length) {
            val codePoint = input.codePointAt(i)
            val charStr = String(Character.toChars(codePoint))
            val charBytes = charStr.toByteArray(Charsets.UTF_8).size
            if (currentBytes + charBytes > maxBytes) break
            builder.append(charStr)
            currentBytes += charBytes
            i += Character.charCount(codePoint)
        }
        return builder.toString().trim().trim('.').ifEmpty { "download" }
    }

    fun resolveNonCollidingBaseName(
        context: Context,
        folderUri: String,
        folderPath: String,
        desiredBaseName: String,
        extension: String,
    ): String {
        val ext = extension.trim().trimStart('.').lowercase()
        val existingNames = mutableSetOf<String>()

        if (folderUri.isNotBlank()) {
            runCatching {
                val treeDoc = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
                treeDoc?.listFiles()?.forEach { doc ->
                    doc.name?.let { existingNames.add(it.lowercase()) }
                }
            }
        }
        if (folderPath.isNotBlank()) {
            runCatching {
                val dir = File(folderPath)
                if (dir.exists() && dir.isDirectory) {
                    dir.list()?.forEach { name -> existingNames.add(name.lowercase()) }
                }
            }
        }

        val initialFullName = if (ext.isNotEmpty()) "$desiredBaseName.$ext" else desiredBaseName
        if (initialFullName.lowercase() !in existingNames) {
            return desiredBaseName
        }

        var counter = 1
        while (counter < 10_000) {
            val candidateBase = "$desiredBaseName ($counter)"
            val candidateFull = if (ext.isNotEmpty()) "$candidateBase.$ext" else candidateBase
            if (candidateFull.lowercase() !in existingNames) {
                return candidateBase
            }
            counter++
        }
        return "$desiredBaseName (${System.currentTimeMillis() % 10000})"
    }
}

enum class DnloadErrorKind {
    UNSUPPORTED_LINK,
    INVALID_LINK,
    UNAVAILABLE_OR_DELETED,
    PRIVATE_OR_AUTH_REQUIRED,
    DRM_PROTECTED,
    STORAGE_OR_PERMISSION,
    OFFLINE,
    NETWORK_FAILURE,
    EXPIRED_MEDIA_URL,
    PLATFORM_TEMPORARY_FAILURE,
}

data class ClassifiedError(
    val kind: DnloadErrorKind,
    val userMessage: String,
    val isRetryable: Boolean,
)

object DnloadErrorClassifier {
    fun classify(throwable: Throwable, isOffline: Boolean = false): ClassifiedError {
        if (isOffline) {
            return ClassifiedError(
                kind = DnloadErrorKind.OFFLINE,
                userMessage = "No internet connection. Check your network and try again.",
                isRetryable = true,
            )
        }

        val raw = (throwable.message ?: "").lowercase()

        return when {
            raw.contains("unsupported url") ||
                raw.contains("no suitable infoextractor") ||
                raw.contains("is not a valid url") && raw.contains("unsupported") ->
                ClassifiedError(
                    kind = DnloadErrorKind.UNSUPPORTED_LINK,
                    userMessage = "This link is not supported.",
                    isRetryable = false,
                )

            raw.contains("is not a valid url") ||
                raw.contains("malformed url") ||
                raw.contains("invalid url") ->
                ClassifiedError(
                    kind = DnloadErrorKind.INVALID_LINK,
                    userMessage = "Enter a valid http or https link.",
                    isRetryable = false,
                )

            raw.contains("drm") ||
                raw.contains("widevine") ||
                raw.contains("encrypted media") ||
                raw.contains("this video is drm protected") ->
                ClassifiedError(
                    kind = DnloadErrorKind.DRM_PROTECTED,
                    userMessage = "DRM-protected media cannot be downloaded.",
                    isRetryable = false,
                )

            raw.contains("private video") ||
                raw.contains("sign in to confirm") ||
                raw.contains("login required") ||
                raw.contains("members-only") ||
                raw.contains("this video is available to this channel's members") ||
                raw.contains("cookies") && raw.contains("sign in") ||
                raw.contains("age-restricted") && raw.contains("sign in") ||
                raw.contains("http error 401") ||
                raw.contains("requires authentication") ->
                ClassifiedError(
                    kind = DnloadErrorKind.PRIVATE_OR_AUTH_REQUIRED,
                    userMessage = "This content is private or requires sign-in.",
                    isRetryable = false,
                )

            raw.contains("video unavailable") ||
                raw.contains("has been removed") ||
                raw.contains("no longer available") ||
                raw.contains("account associated with this video has been terminated") ||
                raw.contains("http error 404") ||
                raw.contains("404 not found") ||
                raw.contains("does not exist") ||
                raw.contains("post not found") ||
                raw.contains("media not found") ->
                ClassifiedError(
                    kind = DnloadErrorKind.UNAVAILABLE_OR_DELETED,
                    userMessage = "This media is unavailable or has been removed.",
                    isRetryable = false,
                )

            raw.contains("no space left on device") ||
                raw.contains("enospc") ||
                raw.contains("permission denied") ||
                raw.contains("eacces") ||
                raw.contains("read-only file system") ||
                raw.contains("folder is not accessible") ->
                ClassifiedError(
                    kind = DnloadErrorKind.STORAGE_OR_PERMISSION,
                    userMessage = "Storage is full or the download folder is inaccessible.",
                    isRetryable = false,
                )

            raw.contains("http error 403") || raw.contains("http error 410") ->
                ClassifiedError(
                    kind = DnloadErrorKind.EXPIRED_MEDIA_URL,
                    userMessage = "Media link expired or access was refused by the server.",
                    isRetryable = true,
                )

            raw.contains("timed out") ||
                raw.contains("timeout") ||
                raw.contains("unable to download webpage") ||
                raw.contains("connection reset") ||
                raw.contains("network is unreachable") ||
                raw.contains("temporary failure in name resolution") ||
                raw.contains("nodename nor servname provided") ||
                raw.contains("ssl") ||
                raw.contains("eof occurred") ->
                ClassifiedError(
                    kind = DnloadErrorKind.NETWORK_FAILURE,
                    userMessage = "Network error while contacting the server.",
                    isRetryable = true,
                )

            else ->
                ClassifiedError(
                    kind = DnloadErrorKind.PLATFORM_TEMPORARY_FAILURE,
                    userMessage = "Temporary platform failure. Please try again.",
                    isRetryable = true,
                )
        }
    }
}

object RetryExecutor {
    private val baseDelaysMs = longArrayOf(2_000L, 5_000L, 10_000L)
    private val retryAfterRegex = Regex("""retry[-_ ]after[:\s]+(\d+)""", RegexOption.IGNORE_CASE)

    fun isDeviceOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Executes [block] up to 4 attempts total (initial + up to 3 automatic retries).
     */
    suspend fun <T> executeWithRetries(
        context: Context,
        onStatusUpdate: (String) -> Unit = {},
        onExpiredUrlRetry: (suspend () -> Unit)? = null,
        block: suspend (attempt: Int) -> Result<T>,
    ): Result<T> {
        val maxAttempts = 4
        var lastError: Throwable = Exception("Operation failed")

        for (attempt in 1..maxAttempts) {
            if (!isDeviceOnline(context)) {
                onStatusUpdate("Waiting for network…")
                var waitedMs = 0L
                while (!isDeviceOnline(context) && waitedMs < 12_000L) {
                    delay(1_000L)
                    waitedMs += 1_000L
                }
                if (!isDeviceOnline(context)) {
                    return Result.failure(
                        Exception("No internet connection. Check your network and try again.")
                    )
                }
            }

            val result = block(attempt)
            if (result.isSuccess) {
                return result
            }

            val ex = result.exceptionOrNull() ?: Exception("Unknown failure")
            if (ex is CancellationException || ex is YoutubeDL.CanceledException) {
                return Result.failure(ex)
            }
            lastError = ex

            val classified = DnloadErrorClassifier.classify(ex, !isDeviceOnline(context))
            if (!classified.isRetryable || attempt >= maxAttempts) {
                return Result.failure(ex)
            }

            if (classified.kind == DnloadErrorKind.EXPIRED_MEDIA_URL && onExpiredUrlRetry != null) {
                runCatching { onExpiredUrlRetry() }
            }

            val baseDelay = baseDelaysMs.getOrElse(attempt - 1) { 10_000L }
            val serverDelaySeconds =
                retryAfterRegex
                    .find(ex.message ?: "")
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toLongOrNull()
            val delayMs =
                if (serverDelaySeconds != null) {
                    (serverDelaySeconds * 1000L).coerceIn(baseDelay, 15_000L)
                } else {
                    baseDelay + Random.nextLong(100L, 450L)
                }

            onStatusUpdate("Retrying… (${attempt + 1}/$maxAttempts)")
            delay(delayMs)
        }

        return Result.failure(lastError)
    }
}

enum class MediaMode {
    VIDEO,
    AUDIO,
}

@Serializable
data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val fps: Int = 0,
    val isBestAvailable: Boolean = false,
    val formatIdSelector: String,
    val estimatedSizeBytes: Long? = null,
    val hasEmbeddedAudio: Boolean = false,
    val compatibleContainers: Set<String> = setOf("mp4", "mkv"),
)

@Serializable
data class VideoContainerOption(
    val ext: String,
    val label: String,
)

@Serializable
data class AudioFormatOption(
    val ext: String,
    val label: String,
    val isNativeStream: Boolean,
    val note: String? = null,
)

@Serializable
data class AudioQualityOption(
    val id: String,
    val label: String,
    val formatIdSelector: String = "",
    val ffmpegAudioQuality: String = "0",
    val estimatedSizeBytes: Long? = null,
)

data class MediaStreamCatalog(
    val hasAnyAudioTrack: Boolean,
    val videoContainers: List<VideoContainerOption>,
    val videoQualitiesByContainer: Map<String, List<VideoQualityOption>>,
    val audioFormats: List<AudioFormatOption>,
    val audioQualitiesByFormat: Map<String, List<AudioQualityOption>>,
)

object StreamCatalogBuilder {
    fun build(info: VideoInfo): MediaStreamCatalog {
        val allFormats = info.formats.orEmpty()
        val durationSec = info.duration ?: 0.0

        val audioOnlyStreams =
            allFormats.filter { it.isAudioOnly() && it.acodec != null && it.acodec != "none" }
        val videoStreams =
            allFormats.filter { it.containsVideo() && (it.height ?: 0.0) > 0.0 }

        val anyMuxedAudio = allFormats.any { it.containsVideo() && it.containsAudio() }
        val hasAnyAudioTrack =
            audioOnlyStreams.isNotEmpty() ||
                anyMuxedAudio ||
                (info.acodec != null && info.acodec != "none")

        val bestAudioStream =
            audioOnlyStreams.maxByOrNull { (it.abr ?: it.tbr ?: 0.0) }
        val bestM4aAudio =
            audioOnlyStreams
                .filter {
                    it.ext.equals("m4a", ignoreCase = true) ||
                        it.acodec?.contains("mp4a", ignoreCase = true) == true ||
                        it.acodec?.contains("aac", ignoreCase = true) == true
                }
                .maxByOrNull { (it.abr ?: it.tbr ?: 0.0) }
        val bestWebmAudio =
            audioOnlyStreams
                .filter {
                    it.ext.equals("webm", ignoreCase = true) ||
                        it.acodec?.contains("opus", ignoreCase = true) == true ||
                        it.acodec?.contains("vorbis", ignoreCase = true) == true
                }
                .maxByOrNull { (it.abr ?: it.tbr ?: 0.0) }

        val hasWebmVideo =
            videoStreams.any {
                it.ext.equals("webm", ignoreCase = true) ||
                    it.vcodec?.startsWith("vp", ignoreCase = true) == true ||
                    it.vcodec?.startsWith("av01", ignoreCase = true) == true
            }

        val containers = buildList {
            add(VideoContainerOption("mp4", "MP4"))
            add(VideoContainerOption("mkv", "MKV"))
            if (hasWebmVideo) {
                add(VideoContainerOption("webm", "WebM"))
            }
        }

        val videoQualitiesByContainer =
            containers.associate { container ->
                val ext = container.ext
                val compatibleStreams =
                    if (ext == "webm") {
                        videoStreams.filter {
                            it.ext.equals("webm", ignoreCase = true) ||
                                it.vcodec?.startsWith("vp", ignoreCase = true) == true ||
                                it.vcodec?.startsWith("av01", ignoreCase = true) == true
                        }
                    } else {
                        videoStreams
                    }

                val qualities =
                    buildVideoQualityListForContainer(
                        containerExt = ext,
                        streams = compatibleStreams.ifEmpty { videoStreams },
                        bestAudioStream = bestAudioStream,
                        bestM4aAudio = bestM4aAudio,
                        bestWebmAudio = bestWebmAudio,
                        durationSec = durationSec,
                        infoFallbackSize = (info.fileSize ?: info.fileSizeApprox)?.toLong(),
                    )
                ext to qualities
            }

        // Audio formats & qualities
        val nativeM4aStreams =
            audioOnlyStreams
                .filter {
                    it.ext.equals("m4a", ignoreCase = true) ||
                        it.acodec?.contains("mp4a", ignoreCase = true) == true ||
                        it.acodec?.contains("aac", ignoreCase = true) == true
                }
                .sortedByDescending { it.abr ?: it.tbr ?: 0.0 }

        val nativeOpusStreams =
            audioOnlyStreams
                .filter {
                    it.acodec?.contains("opus", ignoreCase = true) == true ||
                        it.ext.equals("opus", ignoreCase = true) ||
                        it.ext.equals("webm", ignoreCase = true)
                }
                .sortedByDescending { it.abr ?: it.tbr ?: 0.0 }

        val audioFormats = buildList {
            if (nativeM4aStreams.isNotEmpty()) {
                add(AudioFormatOption("m4a", "M4A", isNativeStream = true))
                add(AudioFormatOption("mp3", "MP3", isNativeStream = false))
            } else {
                add(AudioFormatOption("mp3", "MP3", isNativeStream = false))
                add(AudioFormatOption("m4a", "M4A", isNativeStream = false))
            }
            add(
                AudioFormatOption(
                    "opus",
                    "Opus",
                    isNativeStream = nativeOpusStreams.isNotEmpty(),
                )
            )
            add(
                AudioFormatOption(
                    "flac",
                    "FLAC",
                    isNativeStream = false,
                    note = "Lossless container (does not improve source quality)",
                )
            )
            add(
                AudioFormatOption(
                    "wav",
                    "WAV",
                    isNativeStream = false,
                    note = "Uncompressed PCM (does not improve source quality)",
                )
            )
        }

        val audioQualitiesByFormat =
            audioFormats.associate { audioFormat ->
                val list =
                    when {
                        audioFormat.ext == "m4a" && nativeM4aStreams.isNotEmpty() ->
                            buildNativeAudioQualities(nativeM4aStreams, durationSec)
                        audioFormat.ext == "opus" && nativeOpusStreams.isNotEmpty() ->
                            buildNativeAudioQualities(nativeOpusStreams, durationSec)
                        audioFormat.ext == "flac" || audioFormat.ext == "wav" ->
                            listOf(
                                AudioQualityOption(
                                    id = "source",
                                    label = "Source quality",
                                    ffmpegAudioQuality = "0",
                                )
                            )
                        else ->
                            listOf(
                                AudioQualityOption(
                                    id = "best_320",
                                    label = "Best (320 kbps)",
                                    ffmpegAudioQuality = "320K",
                                ),
                                AudioQualityOption(
                                    id = "high_192",
                                    label = "High (192 kbps)",
                                    ffmpegAudioQuality = "192K",
                                ),
                                AudioQualityOption(
                                    id = "std_128",
                                    label = "Standard (128 kbps)",
                                    ffmpegAudioQuality = "128K",
                                ),
                                AudioQualityOption(
                                    id = "low_96",
                                    label = "Compact (96 kbps)",
                                    ffmpegAudioQuality = "96K",
                                ),
                            )
                    }
                audioFormat.ext to list
            }

        return MediaStreamCatalog(
            hasAnyAudioTrack = hasAnyAudioTrack,
            videoContainers = containers,
            videoQualitiesByContainer = videoQualitiesByContainer,
            audioFormats = audioFormats,
            audioQualitiesByFormat = audioQualitiesByFormat,
        )
    }

    private fun buildVideoQualityListForContainer(
        containerExt: String,
        streams: List<Format>,
        bestAudioStream: Format?,
        bestM4aAudio: Format?,
        bestWebmAudio: Format?,
        durationSec: Double,
        infoFallbackSize: Long?,
    ): List<VideoQualityOption> {
        val preferredAudio =
            when (containerExt) {
                "mp4" -> bestM4aAudio ?: bestAudioStream
                "webm" -> bestWebmAudio ?: bestAudioStream
                else -> bestAudioStream
            }

        // Group streams by (height, highFpsFlag, hdrFlag)
        data class StreamBucketKey(val height: Int, val fpsBucket: Int, val isHdr: Boolean)

        val buckets =
            streams
                .mapNotNull { format ->
                    val height = format.height?.roundToInt() ?: return@mapNotNull null
                    if (height <= 0) return@mapNotNull null
                    val fps = format.fps?.roundToInt() ?: 0
                    val fpsBucket = if (fps > 35) fps else 0
                    val isHdr =
                        format.formatNote?.contains("HDR", ignoreCase = true) == true ||
                            format.vcodec?.contains("vp9.2", ignoreCase = true) == true
                    StreamBucketKey(height, fpsBucket, isHdr) to format
                }
                .groupBy({ it.first }, { it.second })

        // Check which heights have multiple buckets (to know when fps/HDR distinctions matter)
        val heightsWithMultiplefps =
            buckets.keys.groupBy { it.height }.filterValues { it.size > 1 }.keys

        val distinctOptions =
            buckets.entries
                .sortedWith(
                    compareByDescending<Map.Entry<StreamBucketKey, List<Format>>> { it.key.height }
                        .thenByDescending { it.key.fpsBucket }
                        .thenByDescending { it.key.isHdr }
                )
                .mapNotNull { (key, candidates) ->
                    val chosenVideo =
                        candidates.maxWithOrNull(
                            compareBy<Format> {
                                when (containerExt) {
                                    "mp4" ->
                                        if (
                                            it.ext.equals("mp4", true) ||
                                                it.vcodec?.startsWith("avc", true) == true
                                        )
                                            2
                                        else 1
                                    "webm" -> if (it.ext.equals("webm", true)) 2 else 1
                                    else -> 1
                                }
                            }
                                .thenBy { if (it.containsAudio()) 1 else 0 }
                                .thenBy { it.fileSize ?: it.fileSizeApprox ?: 0.0 }
                                .thenBy { it.vbr ?: it.tbr ?: 0.0 }
                        ) ?: return@mapNotNull null

                    val vidId = chosenVideo.formatId ?: return@mapNotNull null
                    val needsSeparateAudio = chosenVideo.isVideoOnly() && preferredAudio != null
                    val audioId = preferredAudio?.formatId
                    val selector =
                        if (needsSeparateAudio && !audioId.isNullOrBlank()) {
                            "$vidId+$audioId/$vidId+bestaudio/$vidId"
                        } else {
                            vidId
                        }

                    val estimatedBytes =
                        estimateCombinedSize(
                            videoFormat = chosenVideo,
                            audioFormat = if (needsSeparateAudio) preferredAudio else null,
                            durationSec = durationSec,
                        )

                    val labelParts = mutableListOf("${key.height}p")
                    if (key.fpsBucket > 35 || key.height in heightsWithMultiplefps && key.fpsBucket > 0) {
                        labelParts.add("${key.fpsBucket} fps")
                    }
                    if (key.isHdr) {
                        labelParts.add("HDR")
                    }

                    VideoQualityOption(
                        id = "${key.height}_${key.fpsBucket}_${if (key.isHdr) "hdr" else "sdr"}",
                        label = labelParts.joinToString(" · "),
                        height = key.height,
                        fps = key.fpsBucket,
                        isBestAvailable = false,
                        formatIdSelector = selector,
                        estimatedSizeBytes = estimatedBytes,
                        hasEmbeddedAudio = chosenVideo.containsAudio() || preferredAudio != null,
                    )
                }

        val topOption = distinctOptions.firstOrNull()
        val bestFormatSelector =
            when (containerExt) {
                "webm" ->
                    topOption?.formatIdSelector
                        ?: "bestvideo[ext=webm]+bestaudio[ext=webm]/best[ext=webm]/best"
                "mp4" ->
                    topOption?.formatIdSelector
                        ?: "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
                else -> topOption?.formatIdSelector ?: "bestvideo+bestaudio/best"
            }

        val bestLabel =
            if (topOption != null) {
                "Best available (${topOption.label})"
            } else {
                "Best available"
            }

        val bestOption =
            VideoQualityOption(
                id = "best",
                label = bestLabel,
                height = topOption?.height ?: Int.MAX_VALUE,
                fps = topOption?.fps ?: 0,
                isBestAvailable = true,
                formatIdSelector = bestFormatSelector,
                estimatedSizeBytes = topOption?.estimatedSizeBytes ?: infoFallbackSize,
                hasEmbeddedAudio = topOption?.hasEmbeddedAudio ?: true,
            )

        return listOf(bestOption) + distinctOptions
    }

    private fun buildNativeAudioQualities(
        streams: List<Format>,
        durationSec: Double,
    ): List<AudioQualityOption> {
        val distinctStreams =
            streams
                .filter { !it.formatId.isNullOrBlank() }
                .distinctBy { (it.abr ?: it.tbr ?: 0.0).roundToInt() / 8 }
                .sortedByDescending { it.abr ?: it.tbr ?: 0.0 }

        val topStream = distinctStreams.firstOrNull()
        val topBitrate = (topStream?.abr ?: topStream?.tbr ?: 0.0).roundToInt()
        val bestLabel =
            if (topBitrate > 0) "Best available (~$topBitrate kbps)" else "Best available"

        val bestOption =
            AudioQualityOption(
                id = "best_native",
                label = bestLabel,
                formatIdSelector = topStream?.formatId ?: "bestaudio/best",
                estimatedSizeBytes =
                    topStream?.let { estimateStreamSize(it, durationSec) },
            )

        if (distinctStreams.size <= 1) {
            return listOf(bestOption)
        }

        val individualOptions =
            distinctStreams.mapNotNull { stream ->
                val formatId = stream.formatId ?: return@mapNotNull null
                val br = (stream.abr ?: stream.tbr ?: 0.0).roundToInt()
                if (br <= 0) return@mapNotNull null
                AudioQualityOption(
                    id = "native_$formatId",
                    label = "$br kbps",
                    formatIdSelector = formatId,
                    estimatedSizeBytes = estimateStreamSize(stream, durationSec),
                )
            }

        return listOf(bestOption) + individualOptions
    }

    private fun estimateCombinedSize(
        videoFormat: Format,
        audioFormat: Format?,
        durationSec: Double,
    ): Long? {
        val vSize = estimateStreamSize(videoFormat, durationSec) ?: return null
        if (audioFormat == null) return vSize
        val aSize = estimateStreamSize(audioFormat, durationSec) ?: return null
        return vSize + aSize
    }

    private fun estimateStreamSize(format: Format, durationSec: Double): Long? {
        val direct = format.fileSize ?: format.fileSizeApprox
        if (direct != null && direct > 0) return direct.toLong()
        val bitrateKbps = format.tbr ?: format.vbr ?: format.abr
        if (bitrateKbps != null && bitrateKbps > 0 && durationSec > 0) {
            return ((bitrateKbps * 1000.0 / 8.0) * durationSec).toLong()
        }
        return null
    }

    fun selectNearestVideoQuality(
        previous: VideoQualityOption?,
        available: List<VideoQualityOption>,
    ): VideoQualityOption {
        if (available.isEmpty()) {
            return VideoQualityOption(
                id = "best",
                label = "Best available",
                height = Int.MAX_VALUE,
                isBestAvailable = true,
                formatIdSelector = "bestvideo+bestaudio/best",
            )
        }
        if (previous == null || previous.isBestAvailable) {
            return available.first()
        }
        available.find { !it.isBestAvailable && it.id == previous.id }?.let { return it }
        available.find { !it.isBestAvailable && it.height == previous.height }?.let { return it }

        val nonBest = available.filter { !it.isBestAvailable }
        return nonBest.minByOrNull { abs(it.height - previous.height) } ?: available.first()
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "Size unknown"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            "%.2f GB".format(mb / 1024.0)
        } else {
            "%.1f MB".format(mb)
        }
    }
}

object FolderAccessManager {
    fun isSetupCompleted(): Boolean = DNLOAD_SETUP_COMPLETED.getBoolean(false)

    fun markSetupCompleted() {
        DNLOAD_SETUP_COMPLETED.updateBoolean(true)
    }

    fun wasNotificationPermissionPrompted(): Boolean =
        DNLOAD_NOTIFICATION_PROMPTED.getBoolean(false)

    fun markNotificationPermissionPrompted() {
        DNLOAD_NOTIFICATION_PROMPTED.updateBoolean(true)
    }

    fun getSavedFolderUri(): String = DNLOAD_FOLDER_URI.getString("")

    fun getSavedFolderName(): String {
        val saved = DNLOAD_FOLDER_NAME.getString("")
        if (saved.isNotBlank()) return saved
        val uri = getSavedFolderUri()
        if (uri.isNotBlank()) return friendlyNameFromUri(Uri.parse(uri))
        return "Not selected"
    }

    fun saveSelectedFolder(context: Context, treeUri: Uri): Boolean {
        return try {
            val flags =
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            val friendly = friendlyNameFromUri(treeUri)
            DNLOAD_FOLDER_URI.updateString(treeUri.toString())
            DNLOAD_FOLDER_NAME.updateString(friendly)
            SDCARD_URI.updateString(treeUri.toString())
            SDCARD_DOWNLOAD.updateBoolean(true)
            markSetupCompleted()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun isDestinationUsable(context: Context, folderUriStr: String = getSavedFolderUri()): Boolean {
        if (folderUriStr.isBlank()) return false
        return try {
            val uri = Uri.parse(folderUriStr)
            val hasPermission =
                context.contentResolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission
                }
            if (!hasPermission) return false
            val docFile = DocumentFile.fromTreeUri(context, uri) ?: return false
            docFile.exists() && docFile.canWrite()
        } catch (_: Exception) {
            false
        }
    }

    fun friendlyNameFromUri(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            when {
                docId.startsWith("primary:") -> {
                    val rel = docId.removePrefix("primary:").trim('/')
                    if (rel.isEmpty()) "Internal storage" else "Internal storage › ${rel.replace("/", " › ")}"
                }
                docId.startsWith("home:") -> {
                    val rel = docId.removePrefix("home:").trim('/')
                    if (rel.isEmpty()) "Documents" else "Documents › ${rel.replace("/", " › ")}"
                }
                docId.contains(":") -> {
                    val parts = docId.split(":", limit = 2)
                    val rel = parts.getOrNull(1)?.trim('/').orEmpty()
                    if (rel.isEmpty()) "External storage (${parts[0]})"
                    else "${parts[0]} › ${rel.replace("/", " › ")}"
                }
                else -> treeUri.lastPathSegment ?: "Selected folder"
            }
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: "Selected folder"
        }
    }

    fun resolveDirectPathIfPrimary(treeUriStr: String): String {
        if (treeUriStr.isBlank()) return ""
        return try {
            val docId = DocumentsContract.getTreeDocumentId(Uri.parse(treeUriStr))
            if (docId.startsWith("primary:")) {
                val rel = docId.removePrefix("primary:").trim('/')
                val root = Environment.getExternalStorageDirectory().absolutePath
                if (rel.isEmpty()) root else "$root/$rel"
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
