package com.audiotools.cuesplitter

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import java.io.File

data class ExportResult(
    val count: Int,
    val destinationLabel: String
)

object SafWorkspace {
    private const val BUFFER_SIZE = 256 * 1024

    fun createWorkDir(context: Context): File {
        val dir = File(context.cacheDir, "cuesplit_${System.currentTimeMillis()}")
        dir.mkdirs()
        return dir
    }

    fun stageUri(context: Context, uri: Uri, displayName: String, workDir: File): File? {
        val safeName = displayName.replace(Regex("""[/\\:*?"<>|]"""), "_").ifBlank { "audio.flac" }
        val dst = File(workDir, safeName)
        return try {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                dst.outputStream().use { out -> inp.copyTo(out, BUFFER_SIZE) }
            } ?: return null
            dst
        } catch (_: Exception) {
            null
        }
    }

    fun exportOutputs(
        context: Context,
        workDir: File,
        outputTreeUri: Uri?,
        skipNames: Set<String>
    ): ExportResult {
        val files = workDir.listFiles()
            ?.filter { it.isFile && it.name !in skipNames }
            ?.filter { it.extension.lowercase() in setOf("flac", "txt") }
            ?.sortedBy { it.name }
            .orEmpty()

        if (files.isEmpty()) return ExportResult(0, "")

        if (outputTreeUri != null) {
            val root = DocumentFile.fromTreeUri(context, outputTreeUri)
            if (root != null && root.canWrite()) {
                var exported = 0
                files.forEach { file ->
                    val mime = if (file.extension.equals("flac", true)) "audio/flac" else "text/plain"
                    root.findFile(file.name)?.delete()
                    val doc = root.createFile(mime, file.name)
                    if (doc != null) {
                        context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                            file.inputStream().use { inp -> inp.copyTo(out, BUFFER_SIZE) }
                        }
                        exported++
                    }
                }
                return ExportResult(exported, root.name ?: "SAF Folder")
            }
        }

        val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val outDir = File(musicDir, "CueSplitter_Output/${workDir.name}")
        outDir.mkdirs()
        files.forEach { it.copyTo(File(outDir, it.name), overwrite = true) }
        return ExportResult(files.size, outDir.absolutePath)
    }

    fun cleanup(workDir: File) {
        try {
            workDir.deleteRecursively()
        } catch (_: Exception) {
        }
    }
}
