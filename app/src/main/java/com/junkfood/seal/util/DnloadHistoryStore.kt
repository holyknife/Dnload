package com.junkfood.seal.util

import com.junkfood.seal.download.Task
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class DnloadHistoryState {
    COMPLETED,
    FAILED,
    INTERRUPTED,
}

@Serializable
data class DnloadHistoryEntry(
    val id: String,
    val title: String,
    val filename: String,
    val url: String,
    val thumbnailUrl: String = "",
    val isAudio: Boolean = false,
    val formatLabel: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val sizeBytes: Long = 0L,
    val filePathOrUri: String = "",
    val state: DnloadHistoryState = DnloadHistoryState.COMPLETED,
    val errorMessage: String = "",
    val savedTask: Task? = null,
    val savedVideoInfo: VideoInfo? = null,
)

object DnloadHistoryStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _entriesFlow = MutableStateFlow<List<DnloadHistoryEntry>>(loadFromDisk())
    val entriesFlow: StateFlow<List<DnloadHistoryEntry>> = _entriesFlow.asStateFlow()

    private fun loadFromDisk(): List<DnloadHistoryEntry> {
        val raw = DNLOAD_HISTORY_RECORDS.getString("")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<DnloadHistoryEntry>>(raw)
                .sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<DnloadHistoryEntry>) {
        runCatching {
            val sorted = list.sortedByDescending { it.timestamp }.take(300)
            DNLOAD_HISTORY_RECORDS.updateString(json.encodeToString(sorted))
        }
    }

    fun upsertEntry(entry: DnloadHistoryEntry) {
        _entriesFlow.update { current ->
            val filtered = current.filterNot { it.id == entry.id }
            val updated = (listOf(entry) + filtered).sortedByDescending { it.timestamp }
            persist(updated)
            updated
        }
    }

    fun removeEntry(entryId: String) {
        _entriesFlow.update { current ->
            val updated = current.filterNot { it.id == entryId }
            persist(updated)
            updated
        }
    }
}

object YtdlpStageParser {
    private val speedRegex = Regex("""at\s+([0-9.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
    private val etaRegex = Regex("""ETA\s+([0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?)""", RegexOption.IGNORE_CASE)

    data class ParsedStage(
        val stageLabel: String,
        val detailLine: String,
        val isPostProcessing: Boolean,
    )

    fun parse(rawLine: String, progressPercent: Float, isAudioConversion: Boolean): ParsedStage {
        val line = rawLine.trim()
        val lower = line.lowercase()

        if (lower.startsWith("[saving]")) {
            return ParsedStage(
                stageLabel = "Saving",
                detailLine = "Saving…",
                isPostProcessing = true,
            )
        }
        if (lower.startsWith("[retrying]")) {
            val detail = line.removePrefix("[Retrying]").removePrefix("[retrying]").trim()
            return ParsedStage(
                stageLabel = detail.ifEmpty { "Retrying…" },
                detailLine = detail.ifEmpty { "Retrying…" },
                isPostProcessing = true,
            )
        }
        if (
            lower.contains("[extractaudio]") ||
                lower.contains("[videoconvertor]") ||
                lower.contains("converting") ||
                (isAudioConversion && progressPercent >= 99.5f)
        ) {
            return ParsedStage(
                stageLabel = "Converting",
                detailLine = "Converting…",
                isPostProcessing = true,
            )
        }
        if (
            lower.contains("[merger]") ||
                lower.contains("merging formats") ||
                lower.contains("[videoremuxer]") ||
                lower.contains("[fixup") ||
                lower.contains("[embedthumbnail]") ||
                lower.contains("[metadata]")
        ) {
            return ParsedStage(
                stageLabel = "Merging",
                detailLine = "Merging…",
                isPostProcessing = true,
            )
        }

        val speed = speedRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
        val eta = etaRegex.find(line)?.groupValues?.getOrNull(1)?.trim()

        val parts = mutableListOf("Downloading")
        if (progressPercent > 0f && progressPercent < 100f) {
            parts.add("${progressPercent.toInt()}%")
        }
        if (!speed.isNullOrBlank() && !speed.contains("Unknown", ignoreCase = true)) {
            parts.add(speed)
        }
        if (!eta.isNullOrBlank() && eta != "00:00") {
            parts.add("$eta left")
        }

        return ParsedStage(
            stageLabel = "Downloading",
            detailLine = parts.joinToString(" · "),
            isPostProcessing = false,
        )
    }
}
