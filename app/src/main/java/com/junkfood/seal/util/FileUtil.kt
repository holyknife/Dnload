package com.junkfood.seal.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.CheckResult
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.junkfood.seal.App.Companion.context
import com.junkfood.seal.R
import java.io.File
import okhttp3.internal.closeQuietly

const val AUDIO_REGEX = "(mp3|aac|opus|m4a|flac|wav|ogg)$"
const val THUMBNAIL_REGEX = "\\.(jpg|png|webp)$"
const val SUBTITLE_REGEX = "\\.(lrc|vtt|srt|ass|json3|srv.|ttml)$"
private const val PRIVATE_DIRECTORY_SUFFIX = ".Dnload"

object FileUtil {
    fun openFileFromResult(downloadResult: Result<List<String>>) {
        val filePaths = downloadResult.getOrNull()
        if (filePaths.isNullOrEmpty()) return
        openFile(filePaths.first()) {
            ToastUtil.makeToastSuspend(context.getString(R.string.file_unavailable))
        }
    }

    inline fun openFile(path: String, onFailureCallback: (Throwable) -> Unit) =
        path
            .runCatching {
                val intent = createIntentForOpeningFile(this) ?: throw IllegalStateException("File unavailable")
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    ToastUtil.makeToastSuspend("No compatible app found to open this file.")
                }
            }
            .onFailure { onFailureCallback(it) }

    fun existsAndNonEmpty(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            if (path.startsWith("content://")) {
                val doc = DocumentFile.fromSingleUri(context, Uri.parse(path))
                doc != null && doc.exists() && doc.length() > 0L
            } else {
                val f = File(path)
                f.exists() && f.isFile && f.length() > 0L
            }
        }.getOrDefault(false)
    }

    private fun createIntentForFile(path: String?): Intent? {
        if (path.isNullOrBlank()) return null

        val pair: Pair<Uri, String?> =
            path
                .runCatching {
                    if (startsWith("content://")) {
                        val parsed = Uri.parse(this)
                        val doc = DocumentFile.fromSingleUri(context, parsed)
                        if (doc?.exists() == true) {
                            val mime =
                                context.contentResolver.getType(doc.uri)
                                    ?: doc.name?.substringAfterLast('.', "")?.let {
                                        MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.lowercase())
                                    }
                            doc.uri to mime
                        } else {
                            null
                        }
                    } else {
                        val file = File(this)
                        if (file.exists()) {
                            val uri = FileProvider.getUriForFile(context, context.getFileProvider(), file)
                            val mime =
                                MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(file.extension.lowercase())
                                    ?: context.contentResolver.getType(uri)
                            uri to mime
                        } else {
                            null
                        }
                    }
                }
                .getOrNull() ?: return null

        val (uri, resolvedMime) = pair
        val mimeType = resolvedMime ?: "*/*"

        return Intent().apply {
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            setDataAndType(uri, mimeType)
            clipData = ClipData(null, arrayOf(mimeType), ClipData.Item(uri))
        }
    }

    fun createIntentForOpeningFile(path: String?): Intent? =
        createIntentForFile(path)?.let {
            it.apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

    fun createIntentForSharingFile(path: String?): Intent? =
        createIntentForFile(path)?.apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, data)
            val mimeType = type ?: data?.let { context.contentResolver.getType(it) } ?: "media/*"
            setDataAndType(this.data, mimeType)
            clipData = ClipData(null, arrayOf(mimeType), ClipData.Item(data))
        }

    fun Context.getFileProvider() = "$packageName.provider"

    fun String.getFileSize(): Long =
        this.run {
            runCatching {
                if (startsWith("content://")) {
                    DocumentFile.fromSingleUri(context, Uri.parse(this))?.length() ?: 0L
                } else {
                    val length = File(this).length()
                    if (length == 0L)
                        DocumentFile.fromSingleUri(context, Uri.parse(this))?.length() ?: 0L
                    else length
                }
            }.getOrDefault(0L)
        }

    fun String.getFileName(): String =
        this.run {
            runCatching {
                if (startsWith("content://")) {
                    DocumentFile.fromSingleUri(context, Uri.parse(this))?.name ?: "download"
                } else {
                    File(this).name.ifEmpty {
                        DocumentFile.fromSingleUri(context, Uri.parse(this))?.name ?: "download"
                    }
                }
            }.getOrDefault("download")
        }

    fun deleteFile(path: String) =
        path.runCatching {
            if (!File(path).delete()) DocumentFile.fromSingleUri(context, Uri.parse(this))?.delete()
        }

    @CheckResult
    fun scanFileToMediaLibraryPostDownload(title: String, downloadDir: String): List<String> =
        File(downloadDir)
            .walkTopDown()
            .filter { it.isFile && it.absolutePath.contains(title) }
            .map { it.absolutePath }
            .toMutableList()
            .apply {
                MediaScannerConnection.scanFile(context, this.toList().toTypedArray(), null, null)
                removeAll {
                    it.contains(Regex(THUMBNAIL_REGEX)) || it.contains(Regex(SUBTITLE_REGEX))
                }
            }

    fun scanDownloadDirectoryToMediaLibrary(downloadDir: String) =
        File(downloadDir)
            .walkTopDown()
            .filter { it.isFile }
            .map { it.absolutePath }
            .run {
                MediaScannerConnection.scanFile(context, this.toList().toTypedArray(), null, null)
            }

    @CheckResult
    fun moveFilesToSdcard(tempPath: File, sdcardUri: String): Result<List<String>> {
        val uriList = mutableListOf<String>()
        val treeUri = Uri.parse(sdcardUri)
        val treeDoc =
            DocumentFile.fromTreeUri(context, treeUri)
                ?: return Result.failure(IllegalStateException("Download folder is not accessible."))
        if (!treeDoc.exists() || !treeDoc.canWrite()) {
            return Result.failure(IllegalStateException("Download folder is not accessible."))
        }

        val destDirUri =
            DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )

        val existingNames =
            treeDoc
                .listFiles()
                .mapNotNull { it.name?.lowercase() }
                .toMutableSet()

        val res =
            tempPath.runCatching {
                val files =
                    walkTopDown()
                        .filter {
                            it.isFile &&
                                !it.name.startsWith(".") &&
                                !it.name.endsWith(".part") &&
                                !it.name.endsWith(".ytdl")
                        }
                        .toList()

                if (files.isEmpty()) {
                    throw IllegalStateException("No output file produced by download engine.")
                }

                files.forEach { sourceFile ->
                    if (sourceFile.length() <= 0L) {
                        throw IllegalStateException("Downloaded file is empty.")
                    }
                    val ext = sourceFile.extension
                    val base = sourceFile.nameWithoutExtension
                    val mimeType =
                        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase())
                            ?: if (ext.lowercase() == "mkv") "video/x-matroska"
                            else if (ext.lowercase() == "opus") "audio/opus"
                            else "*/*"

                    var finalFileName = sourceFile.name
                    var counter = 1
                    while (finalFileName.lowercase() in existingNames) {
                        finalFileName =
                            if (ext.isNotEmpty()) "$base ($counter).$ext" else "$base ($counter)"
                        counter++
                    }
                    existingNames.add(finalFileName.lowercase())

                    val destUri =
                        DocumentsContract.createDocument(
                            context.contentResolver,
                            destDirUri,
                            mimeType,
                            finalFileName,
                        ) ?: throw IllegalStateException("Could not create file in selected folder.")

                    context.contentResolver.openOutputStream(destUri)?.use { outputStream ->
                        sourceFile.inputStream().use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    } ?: throw IllegalStateException("Could not write to selected folder.")

                    val savedDoc = DocumentFile.fromSingleUri(context, destUri)
                    if (savedDoc == null || !savedDoc.exists() || savedDoc.length() <= 0L) {
                        throw IllegalStateException("Failed to verify saved file in destination folder.")
                    }

                    uriList.add(destUri.toString())
                }
                uriList
            }
        runCatching { tempPath.deleteRecursively() }
        return res
    }

    fun clearTempFiles(downloadDir: File): Int {
        var count = 0
        if (!downloadDir.exists()) return 0
        downloadDir.walkTopDown().forEach {
            if (it.isFile && !it.isHidden) {
                if (it.delete()) count++
            }
        }
        return count
    }

    fun Context.getConfigDirectory(): File = cacheDir

    fun Context.getConfigFile(suffix: String = "") = File(getConfigDirectory(), "config$suffix.txt")

    fun Context.getCookiesFile() = File(getConfigDirectory(), "cookies.txt")

    fun getExternalTempDir(): File {
        val base =
            context.getExternalFilesDir("temp_downloads")
                ?: File(context.cacheDir, "temp_downloads")
        return base.apply {
            mkdirs()
            createEmptyFile(".nomedia")
        }
    }

    fun Context.getSdcardTempDir(child: String?): File =
        getExternalTempDir().run {
            val dir = child?.let { resolve(it) } ?: this
            dir.mkdirs()
            dir
        }

    fun Context.getArchiveFile(): File = filesDir.createEmptyFile("archive.txt").getOrThrow()

    fun Context.getInternalTempDir() = File(filesDir, "tmp")

    internal fun getExternalDownloadDirectory() =
        File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Dnload",
            )
            .also { it.mkdir() }

    internal fun getExternalPrivateDownloadDirectory() =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            PRIVATE_DIRECTORY_SUFFIX,
        )

    fun File.createEmptyFile(fileName: String): Result<File> =
        this.runCatching {
                mkdirs()
                resolve(fileName).apply { this@apply.createNewFile() }
            }
            .onFailure { it.printStackTrace() }

    fun writeContentToFile(content: String, file: File): File = file.apply { writeText(content) }

    fun getRealPath(treeUri: Uri): String {
        val path: String = treeUri.path.toString()
        Log.d(TAG, path)
        if (!path.contains("primary:")) {
            return getExternalDownloadDirectory().absolutePath
        }
        val last: String = path.split("primary:").last()
        return Environment.getExternalStorageDirectory().absolutePath + "/$last"
    }

    private const val TAG = "FileUtil"
}
