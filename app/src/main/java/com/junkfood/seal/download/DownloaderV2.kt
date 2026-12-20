package com.junkfood.seal.download

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.documentfile.provider.DocumentFile
import com.junkfood.seal.App
import com.junkfood.seal.R
import com.junkfood.seal.download.Task.DownloadState
import com.junkfood.seal.download.Task.DownloadState.Canceled
import com.junkfood.seal.download.Task.DownloadState.Completed
import com.junkfood.seal.download.Task.DownloadState.Error
import com.junkfood.seal.download.Task.DownloadState.FetchingInfo
import com.junkfood.seal.download.Task.DownloadState.Idle
import com.junkfood.seal.download.Task.DownloadState.ReadyWithInfo
import com.junkfood.seal.download.Task.DownloadState.Running
import com.junkfood.seal.download.Task.RestartableAction.Download
import com.junkfood.seal.download.Task.RestartableAction.FetchInfo
import com.junkfood.seal.download.Task.TypeInfo
import com.junkfood.seal.util.DnloadErrorClassifier
import com.junkfood.seal.util.DnloadHistoryEntry
import com.junkfood.seal.util.DnloadHistoryState
import com.junkfood.seal.util.DnloadHistoryStore
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.FileUtil.getSdcardTempDir
import com.junkfood.seal.util.NotificationUtil
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.RetryExecutor
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.YtdlpStageParser
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.set
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent

private const val TAG = "DownloaderV2"

private const val MAX_CONCURRENCY = 2

interface DownloaderV2 {
    fun getTaskStateMap(): SnapshotStateMap<Task, Task.State>

    fun cancel(task: Task): Boolean

    fun cancel(taskId: String): Boolean {
        return getTaskStateMap().keys.find { it.id == taskId }?.let { cancel(it) } ?: false
    }

    fun restart(task: Task)

    /** Enqueue a [Task] with an empty [Task.State] */
    fun enqueue(task: Task)

    fun enqueue(task: Task, state: Task.State)

    fun enqueue(taskWithState: TaskFactory.TaskWithState) {
        val (task, state) = taskWithState
        enqueue(task, state)
    }

    fun remove(task: Task): Boolean
}

internal object FakeDownloaderV2 : DownloaderV2 {
    override fun getTaskStateMap(): SnapshotStateMap<Task, Task.State> {
        return mutableStateMapOf()
    }

    override fun cancel(task: Task): Boolean {
        return false
    }

    override fun restart(task: Task) {}

    override fun enqueue(task: Task) {}

    override fun enqueue(task: Task, state: Task.State) {}

    override fun remove(task: Task): Boolean {
        return true
    }
}

@OptIn(FlowPreview::class)
class DownloaderV2Impl(private val appContext: Context) : DownloaderV2, KoinComponent {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val taskStateMap = mutableStateMapOf<Task, Task.State>()
    private val snapshotFlow = snapshotFlow { taskStateMap.toMap() }

    init {
        scope.launch(Dispatchers.Default) {
            snapshotFlow
                .onEach { doYourWork() }
                .map { it.countRunning() }
                .distinctUntilChanged()
                .collect { if (it > 0) App.startService() else App.stopService() }
        }

        scope.launch(Dispatchers.IO) {
            enqueueFromBackup()

            snapshotFlow
                .map { it.filter { it.value.downloadState !is Completed } }
                .distinctUntilChanged()
                .collect {
                    it.forEach { Log.d(TAG, it.value.viewState.title) }
                    PreferenceUtil.encodeTaskListBackup(it)
                }
        }
    }

    private fun enqueueFromBackup() {
        val taskList =
            PreferenceUtil.decodeTaskListBackup()
                .filter { it.value.downloadState !is Completed }
                .mapValues { (task, state) ->
                    val preState = state.downloadState
                    val downloadState =
                        when (preState) {
                            is FetchingInfo,
                            Idle -> {
                                Canceled(action = FetchInfo)
                            }
                            is Running -> {
                                recordHistoryEntry(
                                    task = task,
                                    videoInfo = state.videoInfo,
                                    viewState = state.viewState,
                                    status = DnloadHistoryState.INTERRUPTED,
                                    filePath = null,
                                    errorMessage = "Interrupted when app closed",
                                )
                                Canceled(action = Download, progress = preState.progress)
                            }
                            ReadyWithInfo -> {
                                Canceled(action = Download, progress = null)
                            }
                            else -> {
                                preState
                            }
                        }
                    state.copy(downloadState = downloadState)
                }
        taskList.forEach(::enqueue)
    }

    private fun Map<Task, Task.State>.countRunning(): Int = count { (_, state) ->
        state.downloadState is Running || state.downloadState is FetchingInfo
    }

    override fun getTaskStateMap(): SnapshotStateMap<Task, Task.State> {
        return taskStateMap
    }

    override fun enqueue(task: Task) {
        taskStateMap +=
            task to Task.State(Idle, null, Task.ViewState(url = task.url, title = task.url))
    }

    override fun enqueue(task: Task, state: Task.State) {
        taskStateMap += task to state
    }

    override fun remove(task: Task): Boolean {
        if (taskStateMap.contains(task)) {
            taskStateMap.remove(task)
            return true
        }
        return false
    }

    override fun cancel(task: Task): Boolean = task.cancelImpl()

    override fun restart(task: Task) {
        task.restartImpl()
    }

    private var Task.state: Task.State
        get() = taskStateMap[this]!!
        set(value) {
            taskStateMap[this] = value
        }

    private var Task.downloadState: DownloadState
        get() = state.downloadState
        set(value) {
            val prevState = state
            taskStateMap[this] = prevState.copy(downloadState = value)
        }

    private var Task.info: VideoInfo?
        get() = state.videoInfo
        set(value) {
            val prevState = state
            taskStateMap[this] = prevState.copy(videoInfo = value)
        }

    private var Task.viewState: Task.ViewState
        get() = state.viewState
        set(value) {
            val prevState = state
            taskStateMap[this] = prevState.copy(viewState = value)
        }

    private val Task.notificationId: Int
        get() = id.hashCode()

    /** Processes pending tasks, prioritizing downloads, up to [MAX_CONCURRENCY] (2). */
    private fun doYourWork() {
        if (taskStateMap.countRunning() >= MAX_CONCURRENCY) return

        taskStateMap.entries
            .sortedBy { (_, state) -> state.downloadState }
            .firstOrNull { (_, state) ->
                state.downloadState == ReadyWithInfo || state.downloadState == Idle
            }
            ?.let { (task, state) ->
                when (state.downloadState) {
                    Idle -> task.prepare()
                    ReadyWithInfo -> task.download()
                    else -> {
                        throw IllegalStateException()
                    }
                }
            }
    }

    private fun Task.prepare() {
        check(downloadState == Idle)
        if (type is TypeInfo.CustomCommand) {
            execute()
        } else {
            fetchInfo()
        }
    }

    private fun Task.fetchInfo() {
        check(downloadState == Idle)
        val task = this
        val taskInfo = task.type
        val playlistIndex = if (taskInfo is TypeInfo.Playlist) taskInfo.index else null
        scope
            .launch(Dispatchers.Default) {
                RetryExecutor.executeWithRetries(context = appContext) {
                        DownloadUtil.fetchVideoInfoFromUrl(
                            url = url,
                            playlistIndex = playlistIndex,
                            preferences = preferences,
                            taskKey = id,
                        )
                    }
                    .onSuccess {
                        info = it
                        downloadState = ReadyWithInfo
                        viewState = Task.ViewState.fromVideoInfo(it)
                    }
                    .onFailure { throwable ->
                        if (throwable is YoutubeDL.CanceledException) {
                            return@onFailure
                        }
                        val classified =
                            DnloadErrorClassifier.classify(
                                throwable,
                                !RetryExecutor.isDeviceOnline(appContext),
                            )
                        task.downloadState =
                            Error(
                                throwable = throwable,
                                action = FetchInfo,
                                errorMessage = classified.userMessage,
                            )
                        recordHistoryEntry(
                            task = task,
                            videoInfo = info,
                            viewState = viewState,
                            status = DnloadHistoryState.FAILED,
                            filePath = null,
                            errorMessage = classified.userMessage,
                        )
                        NotificationUtil.notifyError(
                            title = viewState.title.ifBlank { url },
                            textId = R.string.download_error_msg,
                            notificationId = notificationId,
                            report = classified.userMessage,
                        )
                    }
            }
            .also { job -> downloadState = FetchingInfo(job = job, taskId = id) }
    }

    private fun Task.download() {
        check(downloadState == ReadyWithInfo && info != null)
        if (type is TypeInfo.CustomCommand) {
            execute()
            return
        }
        val task = this
        scope
            .launch(Dispatchers.Default) {
                var currentVideoInfo = info
                RetryExecutor.executeWithRetries(
                        context = appContext,
                        onStatusUpdate = { statusMsg ->
                            val pre = downloadState
                            if (pre is Running) {
                                downloadState = pre.copy(stage = statusMsg, progressText = statusMsg)
                            }
                        },
                        onExpiredUrlRetry = {
                            val playlistIndex = if (type is TypeInfo.Playlist) type.index else null
                            DownloadUtil.fetchVideoInfoFromUrl(
                                    url = url,
                                    playlistIndex = playlistIndex,
                                    preferences = preferences,
                                    taskKey = "${id}_refresh",
                                )
                                .onSuccess { freshInfo ->
                                    currentVideoInfo = freshInfo
                                    info = freshInfo
                                }
                        },
                    ) {
                        DownloadUtil.downloadVideo(
                            videoInfo = currentVideoInfo,
                            taskId = id,
                            downloadPreferences = preferences,
                            progressCallback = { progressPercentage, _, text ->
                                val progress = (progressPercentage / 100f).coerceIn(0f, 1f)
                                val parsed =
                                    YtdlpStageParser.parse(
                                        rawLine = text,
                                        progressPercent = progressPercentage,
                                        isAudioConversion =
                                            preferences.extractAudio && preferences.convertAudio,
                                    )
                                when (val preState = downloadState) {
                                    is Running -> {
                                        val effectiveProgress =
                                            if (
                                                progress > 0f ||
                                                    preState.progress <= 0f ||
                                                    parsed.isPostProcessing
                                            ) {
                                                progress
                                            } else {
                                                preState.progress
                                            }
                                        downloadState =
                                            preState.copy(
                                                progress = effectiveProgress,
                                                progressText = parsed.detailLine,
                                                stage = parsed.stageLabel,
                                            )
                                        NotificationUtil.notifyProgress(
                                            notificationId = notificationId,
                                            progress = (effectiveProgress * 100f).toInt(),
                                            text = parsed.detailLine,
                                            title = viewState.title,
                                            taskId = id,
                                        )
                                    }
                                    else -> {}
                                }
                            },
                        )
                    }
                    .onSuccess { pathList ->
                        val savedPath = pathList.firstOrNull()
                        downloadState = Completed(savedPath)
                        recordHistoryEntry(
                            task = task,
                            videoInfo = currentVideoInfo,
                            viewState = viewState,
                            status = DnloadHistoryState.COMPLETED,
                            filePath = savedPath,
                            errorMessage = null,
                        )

                        val text =
                            appContext.getString(
                                if (pathList.isEmpty()) R.string.status_completed
                                else R.string.download_finish_notification
                            )
                        FileUtil.createIntentForOpeningFile(savedPath).run {
                            NotificationUtil.finishNotification(
                                notificationId,
                                title = viewState.title,
                                text = text,
                                intent =
                                    if (this != null)
                                        PendingIntent.getActivity(
                                            appContext,
                                            0,
                                            this,
                                            PendingIntent.FLAG_IMMUTABLE,
                                        )
                                    else null,
                            )
                        }
                    }
                    .onFailure { throwable ->
                        if (throwable is YoutubeDL.CanceledException) {
                            return@onFailure
                        }
                        val classified =
                            DnloadErrorClassifier.classify(
                                throwable,
                                !RetryExecutor.isDeviceOnline(appContext),
                            )
                        downloadState =
                            Error(
                                throwable = throwable,
                                action = Download,
                                errorMessage = classified.userMessage,
                            )
                        recordHistoryEntry(
                            task = task,
                            videoInfo = currentVideoInfo,
                            viewState = viewState,
                            status = DnloadHistoryState.FAILED,
                            filePath = null,
                            errorMessage = classified.userMessage,
                        )
                        NotificationUtil.notifyError(
                            title = viewState.title.ifBlank { url },
                            textId = R.string.fetch_info_error_msg,
                            notificationId = notificationId,
                            report = classified.userMessage,
                        )
                    }
            }
            .also { job ->
                downloadState =
                    Running(
                        job = job,
                        taskId = id,
                        progress = 0f,
                        progressText = "Queued",
                        stage = "Downloading",
                    )
            }
    }

    private fun recordHistoryEntry(
        task: Task,
        videoInfo: VideoInfo?,
        viewState: Task.ViewState,
        status: DnloadHistoryState,
        filePath: String?,
        errorMessage: String?,
    ) {
        val isAudio = task.preferences.extractAudio
        val ext =
            when {
                !filePath.isNullOrBlank() &&
                    filePath.contains(".") &&
                    !filePath.startsWith("content://") ->
                    File(filePath).extension.uppercase()
                task.preferences.targetContainerExt.isNotBlank() ->
                    task.preferences.targetContainerExt.uppercase()
                isAudio -> {
                    when (task.preferences.audioFormat) {
                        1 -> "MP3"
                        2 -> "M4A"
                        else -> "OPUS"
                    }
                }
                else -> {
                    when (task.preferences.videoFormat) {
                        1 -> "MKV"
                        2 -> "MP4"
                        else -> "WEBM"
                    }
                }
            }

        var resolvedFileName =
            task.preferences.customFileNameBase
                .ifBlank { task.preferences.newTitle }
                .ifBlank { viewState.title.ifBlank { task.url } }
        var resolvedFileSize = viewState.fileSizeApprox.toLong()

        if (!filePath.isNullOrBlank()) {
            if (filePath.startsWith("content://")) {
                runCatching {
                    val doc = DocumentFile.fromSingleUri(appContext, Uri.parse(filePath))
                    if (doc != null) {
                        doc.name?.let { resolvedFileName = it }
                        if (doc.length() > 0L) resolvedFileSize = doc.length()
                    }
                }
            } else {
                val f = File(filePath)
                if (f.exists()) {
                    resolvedFileName = f.name
                    resolvedFileSize = f.length()
                }
            }
        }

        DnloadHistoryStore.upsertEntry(
            DnloadHistoryEntry(
                id = task.id,
                title = viewState.title.ifBlank { resolvedFileName },
                filename = resolvedFileName,
                url = task.url,
                thumbnailUrl = viewState.thumbnailUrl.orEmpty(),
                isAudio = isAudio,
                formatLabel = ext,
                timestamp = System.currentTimeMillis(),
                sizeBytes = resolvedFileSize,
                filePathOrUri = filePath.orEmpty(),
                state = status,
                errorMessage = errorMessage.orEmpty(),
                savedTask = task,
                savedVideoInfo = videoInfo,
            )
        )
    }

    private fun Task.cancelImpl(): Boolean {
        val taskTempDir = appContext.getSdcardTempDir("task_${abs(id.hashCode())}")
        when (val preState = downloadState) {
            is DownloadState.Cancelable -> {
                val res = YoutubeDL.destroyProcessById(preState.taskId)
                preState.job.cancel()
                val progress = if (preState is Running) preState.progress else null
                NotificationUtil.cancelNotification(notificationId)
                runCatching { taskTempDir.deleteRecursively() }
                downloadState =
                    DownloadState.Canceled(action = preState.action, progress = progress)
                return res || true
            }
            Idle -> {
                runCatching { taskTempDir.deleteRecursively() }
                downloadState = DownloadState.Canceled(action = FetchInfo)
            }
            ReadyWithInfo -> {
                runCatching { taskTempDir.deleteRecursively() }
                downloadState = DownloadState.Canceled(action = Download)
            }
            else -> {
                return false
            }
        }
        return true
    }

    private fun Task.restartImpl() {
        when (val preState = downloadState) {
            is DownloadState.Restartable -> {
                downloadState =
                    when (preState.action) {
                        Download -> ReadyWithInfo
                        FetchInfo -> Idle
                    }
            }
            else -> {
                throw IllegalStateException()
            }
        }
    }

    private fun Task.execute() {
        check(downloadState == Idle)
        check(type is TypeInfo.CustomCommand)
        val template = type.template
        scope
            .launch {
                DownloadUtil.executeCustomCommandTask(url, id, template, preferences) {
                        progressPercentage,
                        _,
                        text ->
                        val progress = progressPercentage / 100f
                        when (val preState = downloadState) {
                            is Running -> {
                                downloadState =
                                    preState.copy(progress = progress, progressText = text)
                                NotificationUtil.makeNotificationForCustomCommand(
                                    notificationId = notificationId,
                                    taskId = id,
                                    progress = progressPercentage.toInt(),
                                    templateName = template.name,
                                    taskUrl = url,
                                    text = text,
                                )
                            }
                            else -> {}
                        }
                    }
                    .onFailure { throwable ->
                        if (throwable is YoutubeDL.CanceledException) {
                            return@onFailure
                        }
                        val classified =
                            DnloadErrorClassifier.classify(
                                throwable,
                                !RetryExecutor.isDeviceOnline(appContext),
                            )
                        downloadState =
                            Error(
                                throwable = throwable,
                                action = Download,
                                errorMessage = classified.userMessage,
                            )
                        NotificationUtil.notifyError(
                            title = viewState.title,
                            textId = R.string.fetch_info_error_msg,
                            notificationId = notificationId,
                            report = classified.userMessage,
                        )
                    }
                    .onSuccess {
                        downloadState = Completed(null)
                        val text = appContext.getString(R.string.status_completed)
                        NotificationUtil.finishNotification(
                            notificationId = notificationId,
                            title = viewState.title,
                            text = text,
                            intent = null,
                        )
                    }
            }
            .also { downloadState = Running(job = it, taskId = id) }
    }
}
