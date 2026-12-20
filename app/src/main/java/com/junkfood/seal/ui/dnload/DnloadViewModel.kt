package com.junkfood.seal.ui.dnload

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.junkfood.seal.App
import com.junkfood.seal.download.DownloaderV2
import com.junkfood.seal.download.Task
import com.junkfood.seal.util.AudioFormatOption
import com.junkfood.seal.util.AudioQualityOption
import com.junkfood.seal.util.DARK_THEME_VALUE
import com.junkfood.seal.util.DnloadErrorClassifier
import com.junkfood.seal.util.DnloadHistoryEntry
import com.junkfood.seal.util.DnloadHistoryStore
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.FilenameSanitizer
import com.junkfood.seal.util.FolderAccessManager
import com.junkfood.seal.util.MediaMode
import com.junkfood.seal.util.MediaStreamCatalog
import com.junkfood.seal.util.PlaylistEntry
import com.junkfood.seal.util.PlaylistResult
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getInt
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.RetryExecutor
import com.junkfood.seal.util.StreamCatalogBuilder
import com.junkfood.seal.util.UpdateUtil
import com.junkfood.seal.util.UrlValidationResult
import com.junkfood.seal.util.UrlValidator
import com.junkfood.seal.util.VideoContainerOption
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.VideoQualityOption
import com.junkfood.seal.util.YT_DLP_VERSION
import com.junkfood.seal.util.YoutubeDLInfo
import com.yausername.youtubedl_android.YoutubeDL
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ActiveSelectorPanel {
    NONE,
    QUALITY,
    FORMAT,
}

enum class DnloadDestination {
    DOWNLOADS,
    HISTORY,
    LICENCES,
}

data class FetchedMediaState(
    val sourceUrl: String,
    val videoInfo: VideoInfo,
    val title: String,
    val durationSeconds: Int,
    val domain: String,
    val thumbnailUrl: String?,
    val catalog: MediaStreamCatalog,
    val selectedMode: MediaMode,
    val selectedVideoContainer: VideoContainerOption?,
    val selectedVideoQuality: VideoQualityOption?,
    val selectedAudioFormat: AudioFormatOption?,
    val selectedAudioQuality: AudioQualityOption?,
    val activePanel: ActiveSelectorPanel = ActiveSelectorPanel.NONE,
    val customFileName: String = "",
)

data class PlaylistSelectionState(
    val sourceUrl: String,
    val playlistTitle: String,
    val entries: List<PlaylistEntry>,
    val selectedIndices: Set<Int>,
    val selectedMode: MediaMode = MediaMode.VIDEO,
)

data class DnloadUiState(
    val destination: DnloadDestination = DnloadDestination.DOWNLOADS,
    val showFirstLaunchSetup: Boolean = false,
    val hasValidFolder: Boolean = false,
    val selectedFolderName: String = "Not selected",
    val promptFolderBeforeDownload: Boolean = false,
    val linkInput: String = "",
    val isFetching: Boolean = false,
    val inlineMessage: String? = null,
    val isInlineError: Boolean = false,
    val fetchedMedia: FetchedMediaState? = null,
    val playlistSelection: PlaylistSelectionState? = null,
    val themeMode: Int = DARK_THEME_VALUE.getInt(0), // 0 = System, 1 = Light, 2 = Dark
    val engineVersion: String = YT_DLP_VERSION.getString("Bundled"),
    val isUpdatingEngine: Boolean = false,
    val engineUpdateMessage: String? = null,
    val snackbarMessage: String? = null,
)

class DnloadViewModel(
    private val downloader: DownloaderV2,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DnloadUiState())
    val uiState: StateFlow<DnloadUiState> = _uiState.asStateFlow()

    val historyFlow: StateFlow<List<DnloadHistoryEntry>> = DnloadHistoryStore.entriesFlow
    val taskStateMap = downloader.getTaskStateMap()

    private var fetchRequestId: Long = 0L
    private var activeFetchJob: Job? = null
    private var activeFetchTaskKey: String? = null

    init {
        refreshFolderStatus()
    }

    fun refreshFolderStatus() {
        val context = App.context
        val hasValid = FolderAccessManager.isDestinationUsable(context)
        val firstLaunchDone = FolderAccessManager.isSetupCompleted()
        val folderName = FolderAccessManager.getSavedFolderName()
        _uiState.update {
            it.copy(
                hasValidFolder = hasValid,
                selectedFolderName = folderName,
                showFirstLaunchSetup = !firstLaunchDone && !hasValid,
                engineVersion = YT_DLP_VERSION.getString("Bundled").ifBlank { "Bundled" },
            )
        }
    }

    fun onFolderPicked(context: Context, uri: Uri?) {
        if (uri == null) {
            return
        }
        val persisted = FolderAccessManager.saveSelectedFolder(context, uri)
        val hasValid = FolderAccessManager.isDestinationUsable(context)
        val folderName = FolderAccessManager.getSavedFolderName()
        _uiState.update {
            it.copy(
                hasValidFolder = hasValid && persisted,
                selectedFolderName = folderName,
                showFirstLaunchSetup = false,
                promptFolderBeforeDownload = false,
                inlineMessage =
                    if (hasValid) null
                    else "Could not access selected folder. Please choose another folder.",
                isInlineError = !hasValid,
            )
        }
    }

    fun onLinkInputChanged(newText: String) {
        _uiState.update {
            it.copy(
                linkInput = newText,
                inlineMessage = null,
                isInlineError = false,
            )
        }
    }

    fun onPasteClicked(clipboardText: String?) {
        val text = clipboardText?.trim().orEmpty()
        if (text.isEmpty()) {
            _uiState.update {
                it.copy(
                    inlineMessage = "Clipboard is empty.",
                    isInlineError = false,
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                linkInput = text,
                inlineMessage = null,
                isInlineError = false,
            )
        }
    }

    fun onSharedInput(sharedText: String?) {
        val raw = sharedText?.trim().orEmpty()
        if (raw.isEmpty()) return
        val validation = UrlValidator.validateInput(raw)
        val resolvedText =
            when (validation) {
                is UrlValidationResult.Valid -> validation.url
                else -> raw
            }
        _uiState.update {
            it.copy(
                destination = DnloadDestination.DOWNLOADS,
                linkInput = resolvedText,
                inlineMessage =
                    if (validation is UrlValidationResult.MultipleUrls) validation.message
                    else null,
                isInlineError = validation is UrlValidationResult.MultipleUrls,
            )
        }
    }

    fun onClearLinkInput() {
        cancelInFlightFetch()
        _uiState.update {
            it.copy(
                linkInput = "",
                isFetching = false,
                inlineMessage = null,
                isInlineError = false,
            )
        }
    }

    fun onClearFetchedMedia() {
        _uiState.update {
            it.copy(
                fetchedMedia = null,
                playlistSelection = null,
                inlineMessage = null,
                isInlineError = false,
            )
        }
    }

    private fun cancelInFlightFetch() {
        activeFetchTaskKey?.let { key ->
            runCatching { YoutubeDL.destroyProcessById(key) }
        }
        activeFetchTaskKey = null
        activeFetchJob?.cancel()
        activeFetchJob = null
    }

    fun onFetchClicked() {
        val rawInput = _uiState.value.linkInput
        when (val validation = UrlValidator.validateInput(rawInput)) {
            is UrlValidationResult.Empty -> {
                _uiState.update {
                    it.copy(
                        inlineMessage = "Paste a video link first.",
                        isInlineError = true,
                    )
                }
            }
            is UrlValidationResult.MultipleUrls -> {
                _uiState.update {
                    it.copy(
                        inlineMessage = validation.message,
                        isInlineError = true,
                    )
                }
            }
            is UrlValidationResult.Invalid -> {
                _uiState.update {
                    it.copy(
                        inlineMessage = validation.message,
                        isInlineError = true,
                    )
                }
            }
            is UrlValidationResult.Valid -> {
                startFetch(validation.url, playlistIndex = null)
            }
        }
    }

    private fun startFetch(url: String, playlistIndex: Int?) {
        cancelInFlightFetch()
        val context = App.context
        val requestId = ++fetchRequestId
        val taskKey = "dnload_fetch_${requestId}"
        activeFetchTaskKey = taskKey

        _uiState.update {
            it.copy(
                isFetching = true,
                inlineMessage = null,
                isInlineError = false,
                fetchedMedia = null,
                playlistSelection = null,
            )
        }

        activeFetchJob =
            viewModelScope.launch(Dispatchers.IO) {
                val result: Result<YoutubeDLInfo> =
                    if (playlistIndex != null) {
                        RetryExecutor.executeWithRetries(context = context) {
                            DownloadUtil.fetchVideoInfoFromUrl(
                                url = url,
                                playlistIndex = playlistIndex,
                                taskKey = taskKey,
                            )
                        }
                    } else {
                        RetryExecutor.executeWithRetries(context = context) {
                            DownloadUtil.getPlaylistOrVideoInfo(
                                playlistURL = url,
                                taskKey = taskKey,
                            )
                        }
                    }

                withContext(Dispatchers.Main) {
                    if (requestId != fetchRequestId) {
                        return@withContext
                    }
                    result
                        .onSuccess { infoResult ->
                            when (infoResult) {
                                is PlaylistResult -> {
                                    val entries = infoResult.entries.orEmpty()
                                    if (entries.isEmpty()) {
                                        _uiState.update {
                                            it.copy(
                                                isFetching = false,
                                                inlineMessage =
                                                    "This playlist is empty or unavailable.",
                                                isInlineError = true,
                                            )
                                        }
                                    } else if (entries.size == 1) {
                                        startFetch(url, playlistIndex = 1)
                                    } else {
                                        _uiState.update {
                                            it.copy(
                                                isFetching = false,
                                                playlistSelection =
                                                    PlaylistSelectionState(
                                                        sourceUrl = url,
                                                        playlistTitle =
                                                            infoResult.title?.ifBlank { "Playlist" }
                                                                ?: "Playlist",
                                                        entries = entries,
                                                        selectedIndices = setOf(1),
                                                    ),
                                            )
                                        }
                                    }
                                }
                                is VideoInfo -> {
                                    val catalog = StreamCatalogBuilder.build(infoResult)
                                    val defaultVideoContainer =
                                        catalog.videoContainers.firstOrNull()
                                    val defaultVideoQualities =
                                        defaultVideoContainer?.let {
                                            catalog.videoQualitiesByContainer[it.ext]
                                        }.orEmpty()
                                    val defaultVideoQuality = defaultVideoQualities.firstOrNull()

                                    val defaultAudioFormat = catalog.audioFormats.firstOrNull()
                                    val defaultAudioQualities =
                                        defaultAudioFormat?.let {
                                            catalog.audioQualitiesByFormat[it.ext]
                                        }.orEmpty()
                                    val defaultAudioQuality = defaultAudioQualities.firstOrNull()

                                    val defaultMode =
                                        if (defaultVideoQualities.isNotEmpty()) MediaMode.VIDEO
                                        else MediaMode.AUDIO

                                    val domain =
                                        UrlValidator.extractDomain(
                                            infoResult.webpageUrl ?: infoResult.originalUrl ?: url,
                                            infoResult.webpageUrlDomain,
                                        )

                                    _uiState.update {
                                        it.copy(
                                            isFetching = false,
                                            inlineMessage = null,
                                            isInlineError = false,
                                            fetchedMedia =
                                                FetchedMediaState(
                                                    sourceUrl = url,
                                                    videoInfo = infoResult,
                                                    title =
                                                        infoResult.title.ifBlank {
                                                            domain.ifBlank { "Video" }
                                                        },
                                                    durationSeconds =
                                                        infoResult.duration?.roundToInt() ?: 0,
                                                    domain = domain,
                                                    thumbnailUrl = infoResult.thumbnail,
                                                    catalog = catalog,
                                                    selectedMode = defaultMode,
                                                    selectedVideoContainer = defaultVideoContainer,
                                                    selectedVideoQuality = defaultVideoQuality,
                                                    selectedAudioFormat = defaultAudioFormat,
                                                    selectedAudioQuality = defaultAudioQuality,
                                                    activePanel = ActiveSelectorPanel.NONE,
                                                    customFileName = "",
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                        .onFailure { throwable ->
                            if (throwable is YoutubeDL.CanceledException) {
                                _uiState.update { it.copy(isFetching = false) }
                                return@onFailure
                            }
                            val classified =
                                DnloadErrorClassifier.classify(
                                    throwable,
                                    !RetryExecutor.isDeviceOnline(context),
                                )
                            _uiState.update {
                                it.copy(
                                    isFetching = false,
                                    inlineMessage = classified.userMessage,
                                    isInlineError = true,
                                )
                            }
                        }
                }
            }
    }

    fun onMediaModeSelected(mode: MediaMode) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            // Switching between Video and Audio closes any open dropdown/sheet immediately
            state.copy(
                fetchedMedia =
                    current.copy(
                        selectedMode = mode,
                        activePanel = ActiveSelectorPanel.NONE,
                    )
            )
        }
    }

    fun onToggleSelectorPanel(panel: ActiveSelectorPanel) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            val nextPanel = if (current.activePanel == panel) ActiveSelectorPanel.NONE else panel
            state.copy(fetchedMedia = current.copy(activePanel = nextPanel))
        }
    }

    fun onSelectVideoQuality(option: VideoQualityOption) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            state.copy(
                fetchedMedia =
                    current.copy(
                        selectedVideoQuality = option,
                        activePanel = ActiveSelectorPanel.NONE,
                    )
            )
        }
    }

    fun onSelectVideoContainer(option: VideoContainerOption) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            val availableQualities =
                current.catalog.videoQualitiesByContainer[option.ext].orEmpty()
            val nearestQuality =
                StreamCatalogBuilder.selectNearestVideoQuality(
                    previous = current.selectedVideoQuality,
                    available = availableQualities,
                )
            state.copy(
                fetchedMedia =
                    current.copy(
                        selectedVideoContainer = option,
                        selectedVideoQuality = nearestQuality,
                        activePanel = ActiveSelectorPanel.NONE,
                    )
            )
        }
    }

    fun onSelectAudioQuality(option: AudioQualityOption) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            state.copy(
                fetchedMedia =
                    current.copy(
                        selectedAudioQuality = option,
                        activePanel = ActiveSelectorPanel.NONE,
                    )
            )
        }
    }

    fun onSelectAudioFormat(option: AudioFormatOption) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            val qualities = current.catalog.audioQualitiesByFormat[option.ext].orEmpty()
            state.copy(
                fetchedMedia =
                    current.copy(
                        selectedAudioFormat = option,
                        selectedAudioQuality = qualities.firstOrNull(),
                        activePanel = ActiveSelectorPanel.NONE,
                    )
            )
        }
    }

    fun onCustomFileNameChanged(value: String) {
        _uiState.update { state ->
            val current = state.fetchedMedia ?: return@update state
            state.copy(fetchedMedia = current.copy(customFileName = value))
        }
    }

    fun onDownloadClicked() {
        val context = App.context
        if (!FolderAccessManager.isDestinationUsable(context)) {
            _uiState.update {
                it.copy(
                    hasValidFolder = false,
                    promptFolderBeforeDownload = true,
                    inlineMessage = "Please choose an accessible download folder before downloading.",
                    isInlineError = true,
                )
            }
            return
        }

        val media = _uiState.value.fetchedMedia ?: return
        val isAudio = media.selectedMode == MediaMode.AUDIO
        val folderUri = FolderAccessManager.getSavedFolderUri()
        val folderDirectPath = FolderAccessManager.resolveDirectPathIfPrimary(folderUri)

        val targetExt: String
        val formatId: String
        val videoFormatCode: Int
        val audioFormatCode: Int
        val convertAudio: Boolean
        val mergeAudio: Boolean
        val mergeToMkv: Boolean
        val audioQualityArg: String

        if (isAudio) {
            val formatOpt = media.selectedAudioFormat ?: return
            val qualityOpt = media.selectedAudioQuality
            targetExt = formatOpt.ext.lowercase()
            formatId = qualityOpt?.formatIdSelector.orEmpty()
            videoFormatCode = 0
            audioFormatCode =
                when (targetExt) {
                    "mp3" -> 1
                    "m4a" -> 2
                    "opus" -> 3
                    else -> 0
                }
            convertAudio = !formatOpt.isNativeStream
            mergeAudio = false
            mergeToMkv = false
            audioQualityArg = qualityOpt?.ffmpegAudioQuality ?: "0"
        } else {
            val containerOpt = media.selectedVideoContainer ?: return
            val qualityOpt = media.selectedVideoQuality
            targetExt = containerOpt.ext.lowercase()
            formatId = qualityOpt?.formatIdSelector.orEmpty()
            videoFormatCode =
                when (targetExt) {
                    "mkv" -> 1
                    "mp4" -> 2
                    "webm" -> 3
                    else -> 0
                }
            audioFormatCode = 0
            convertAudio = false
            mergeAudio = qualityOpt?.hasEmbeddedAudio ?: true
            mergeToMkv = targetExt == "mkv"
            audioQualityArg = "0"
        }

        val sanitizedBase =
            FilenameSanitizer.sanitizeBaseName(
                customInput = media.customFileName,
                fallbackTitle = media.title,
                targetExtension = targetExt,
            )
        val uniqueBaseName =
            FilenameSanitizer.resolveNonCollidingBaseName(
                context = context,
                folderUri = folderUri,
                folderPath = folderDirectPath,
                desiredBaseName = sanitizedBase,
                extension = targetExt,
            )

        val basePrefs = DownloadUtil.DownloadPreferences.createFromPreferences()
        val taskPrefs =
            basePrefs.copy(
                extractAudio = isAudio,
                formatIdString = formatId,
                videoFormat = videoFormatCode,
                audioFormat = audioFormatCode,
                convertAudio = convertAudio,
                isConvertedAudio = convertAudio,
                audioQualityArg = audioQualityArg,
                targetContainerExt = targetExt,
                mergeAudioStream = mergeAudio,
                mergeToMkv = mergeToMkv,
                newTitle = uniqueBaseName,
                customFileNameBase = uniqueBaseName,
                sdcard = folderUri.isNotBlank(),
                sdcardUri = folderUri,
                commandDirectory = "",
            )

        val task =
            Task(
                url = media.sourceUrl,
                type = Task.TypeInfo.URL,
                preferences = taskPrefs,
            )
        val viewState =
            Task.ViewState.fromVideoInfo(media.videoInfo).copy(
                title = uniqueBaseName,
            )

        downloader.enqueue(
            task = task,
            state =
                Task.State(
                    downloadState = Task.DownloadState.ReadyWithInfo,
                    videoInfo = media.videoInfo,
                    viewState = viewState,
                ),
        )

        _uiState.update {
            it.copy(
                fetchedMedia = null,
                linkInput = "",
                inlineMessage = null,
                isInlineError = false,
            )
        }
    }

    fun onTogglePlaylistItem(index1Based: Int) {
        _uiState.update { state ->
            val pl = state.playlistSelection ?: return@update state
            val updated =
                if (pl.selectedIndices.contains(index1Based)) {
                    pl.selectedIndices - index1Based
                } else {
                    pl.selectedIndices + index1Based
                }
            state.copy(playlistSelection = pl.copy(selectedIndices = updated))
        }
    }

    fun onSelectAllPlaylistItems() {
        _uiState.update { state ->
            val pl = state.playlistSelection ?: return@update state
            val allIndices = pl.entries.indices.map { it + 1 }.toSet()
            state.copy(playlistSelection = pl.copy(selectedIndices = allIndices))
        }
    }

    fun onPlaylistModeChanged(mode: MediaMode) {
        _uiState.update { state ->
            val pl = state.playlistSelection ?: return@update state
            state.copy(playlistSelection = pl.copy(selectedMode = mode))
        }
    }

    fun onDismissPlaylistSheet() {
        _uiState.update { it.copy(playlistSelection = null) }
    }

    fun onConfirmPlaylistSelection() {
        val context = App.context
        val pl = _uiState.value.playlistSelection ?: return
        if (pl.selectedIndices.isEmpty()) return

        if (pl.selectedIndices.size == 1) {
            val singleIndex = pl.selectedIndices.first()
            _uiState.update { it.copy(playlistSelection = null) }
            startFetch(pl.sourceUrl, playlistIndex = singleIndex)
            return
        }

        if (!FolderAccessManager.isDestinationUsable(context)) {
            _uiState.update {
                it.copy(
                    hasValidFolder = false,
                    promptFolderBeforeDownload = true,
                )
            }
            return
        }

        val isAudio = pl.selectedMode == MediaMode.AUDIO
        val folderUri = FolderAccessManager.getSavedFolderUri()
        val folderPath = FolderAccessManager.resolveDirectPathIfPrimary(folderUri)
        val targetExt = if (isAudio) "m4a" else "mp4"
        val basePrefs = DownloadUtil.DownloadPreferences.createFromPreferences()

        pl.selectedIndices.sorted().forEach { index ->
            val entry = pl.entries.getOrNull(index - 1)
            val entryTitle = entry?.title?.ifBlank { "Item $index" } ?: "Item $index"
            val sanitized =
                FilenameSanitizer.sanitizeBaseName(
                    customInput = "",
                    fallbackTitle = entryTitle,
                    targetExtension = targetExt,
                )
            val uniqueTitle =
                FilenameSanitizer.resolveNonCollidingBaseName(
                    context = context,
                    folderUri = folderUri,
                    folderPath = folderPath,
                    desiredBaseName = sanitized,
                    extension = targetExt,
                )
            val taskPrefs =
                basePrefs.copy(
                    extractAudio = isAudio,
                    videoFormat = if (isAudio) 0 else 2,
                    audioFormat = if (isAudio) 2 else 0,
                    targetContainerExt = targetExt,
                    mergeAudioStream = !isAudio,
                    newTitle = uniqueTitle,
                    customFileNameBase = uniqueTitle,
                    sdcard = folderUri.isNotBlank(),
                    sdcardUri = folderUri,
                )
            val task =
                Task(
                    url = pl.sourceUrl,
                    type = Task.TypeInfo.Playlist(index),
                    preferences = taskPrefs,
                )
            val viewState =
                Task.ViewState(
                    url = entry?.url ?: pl.sourceUrl,
                    title = uniqueTitle,
                    duration = entry?.duration?.roundToInt() ?: 0,
                    thumbnailUrl = entry?.thumbnails?.lastOrNull()?.url,
                )
            downloader.enqueue(
                task = task,
                state =
                    Task.State(
                        downloadState = Task.DownloadState.Idle,
                        videoInfo = null,
                        viewState = viewState,
                    ),
            )
        }

        _uiState.update {
            it.copy(
                playlistSelection = null,
                linkInput = "",
            )
        }
    }

    fun cancelTask(task: Task) {
        downloader.cancel(task)
        downloader.remove(task)
    }

    fun retryTask(task: Task) {
        downloader.restart(task)
    }

    fun removeTask(task: Task) {
        downloader.remove(task)
    }

    fun retryHistoryEntry(entry: DnloadHistoryEntry) {
        val context = App.context
        if (!FolderAccessManager.isDestinationUsable(context)) {
            _uiState.update {
                it.copy(
                    destination = DnloadDestination.DOWNLOADS,
                    promptFolderBeforeDownload = true,
                    inlineMessage = "Choose a download folder before retrying.",
                    isInlineError = true,
                )
            }
            return
        }
        val folderUri = FolderAccessManager.getSavedFolderUri()
        val folderPath = FolderAccessManager.resolveDirectPathIfPrimary(folderUri)
        val ext = entry.formatLabel.lowercase().ifBlank { if (entry.isAudio) "m4a" else "mp4" }
        val sanitizedBase =
            FilenameSanitizer.sanitizeBaseName(
                customInput = entry.filename,
                fallbackTitle = entry.title,
                targetExtension = ext,
            )
        val uniqueBase =
            FilenameSanitizer.resolveNonCollidingBaseName(
                context = context,
                folderUri = folderUri,
                folderPath = folderPath,
                desiredBaseName = sanitizedBase,
                extension = ext,
            )

        val basePrefs =
            entry.savedTask?.preferences ?: DownloadUtil.DownloadPreferences.createFromPreferences()
        val taskPrefs =
            basePrefs.copy(
                extractAudio = entry.isAudio,
                newTitle = uniqueBase,
                customFileNameBase = uniqueBase,
                sdcard = folderUri.isNotBlank(),
                sdcardUri = folderUri,
            )
        val task =
            Task(
                url = entry.url,
                type = entry.savedTask?.type ?: Task.TypeInfo.URL,
                preferences = taskPrefs,
            )
        val hasSavedVideoInfo = entry.savedVideoInfo != null
        downloader.enqueue(
            task = task,
            state =
                Task.State(
                    downloadState =
                        if (hasSavedVideoInfo) Task.DownloadState.ReadyWithInfo
                        else Task.DownloadState.Idle,
                    videoInfo = entry.savedVideoInfo,
                    viewState =
                        Task.ViewState(
                            url = entry.url,
                            title = uniqueBase,
                            thumbnailUrl = entry.thumbnailUrl,
                        ),
                ),
        )
        _uiState.update { it.copy(destination = DnloadDestination.DOWNLOADS) }
    }

    fun removeHistoryEntry(id: String) {
        DnloadHistoryStore.removeEntry(id)
    }

    fun setDestination(destination: DnloadDestination) {
        _uiState.update { it.copy(destination = destination) }
    }

    fun setThemeMode(mode: Int) {
        PreferenceUtil.modifyDarkThemePreference(darkThemeValue = mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun updateDownloadEngine() {
        if (_uiState.value.isUpdatingEngine) return
        _uiState.update {
            it.copy(
                isUpdatingEngine = true,
                engineUpdateMessage = "Checking for engine updates…",
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { UpdateUtil.updateYtDlp() }
                .onSuccess { status ->
                    val ver = YT_DLP_VERSION.getString("Bundled").ifBlank { "Bundled" }
                    val msg =
                        when (status) {
                            YoutubeDL.UpdateStatus.DONE -> "Updated engine to $ver"
                            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                                "Engine is up to date ($ver)"
                            else -> "Engine version: $ver"
                        }
                    _uiState.update {
                        it.copy(
                            isUpdatingEngine = false,
                            engineVersion = ver,
                            engineUpdateMessage = msg,
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            isUpdatingEngine = false,
                            engineUpdateMessage = "Could not check engine updates right now.",
                        )
                    }
                }
        }
    }

    fun showTransientMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeTransientMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
