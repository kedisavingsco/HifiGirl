package com.audiotools.cuesplitter

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

enum class ThreadBudget(val labelEn: String, val labelRu: String, val ffmpegArg: String) {
    AUTO("Auto", "Авто", "0"),
    FOUR("4 Threads", "4 потока", "4"),
    TWO("2 Threads", "2 потока", "2"),
    ONE("1 Thread", "1 поток", "1")
}

data class SplitConfig(
    val headroomDb: Double = -3.5,
    val output24Bit: Boolean = false,
    val stripGhostCueSheet: Boolean = true,
    val applyReplayGain: Boolean = true,
    val embedCoverArt: Boolean = true,
    val exportReplayGainLog: Boolean = true,
    val threadBudget: ThreadBudget = ThreadBudget.AUTO
)

data class SplitEngineStatus(
    val ffmpegPath: String?,
    val metaflacPath: String?
) {
    val ready: Boolean get() = ffmpegPath != null && metaflacPath != null
}

data class SplitResult(
    val success: Boolean,
    val trackCount: Int,
    val summary: String,
    val replayGainLog: String? = null
)

object CueSplitCommandBuilder {
    fun buildTrackSliceArgs(
        ffmpegBin: String,
        masterImagePath: String,
        outputFlacPath: String,
        track: CueTrack,
        cue: ParsedCueSheet,
        config: SplitConfig
    ): List<String> {
        val args = mutableListOf(
            ffmpegBin, "-nostdin", "-y",
            "-threads", config.threadBudget.ffmpegArg,
            "-hide_banner", "-loglevel", "error",
            "-ss", track.startSecondsFormatted
        )
        track.durationSecondsFormatted?.let { dur ->
            args.addAll(listOf("-t", dur))
        }
        args.addAll(listOf("-i", masterImagePath, "-map", "0:a:0"))

        val sampleFmt = if (config.output24Bit) "s32" else "s16"
        if (abs(config.headroomDb) >= 0.05) {
            val gainStr = String.format(Locale.US, "%.1fdB", config.headroomDb)
            args.addAll(listOf("-af", "aformat=sample_fmts=dblp,volume=$gainStr:precision=double"))
        }

        args.addAll(
            listOf(
                "-c:a", "flac",
                "-compression_level", "8",
                "-sample_fmt", sampleFmt,
                "-ac", "2",
                "-metadata", "title=${track.title}",
                "-metadata", "artist=${track.performer}",
                "-metadata", "album=${cue.albumTitle}",
                "-metadata", "album_artist=${cue.albumArtist}",
                "-metadata", "track=${track.number}/${cue.tracks.size}"
            )
        )
        if (cue.date.isNotBlank()) args.addAll(listOf("-metadata", "date=${cue.date}"))
        if (cue.genre.isNotBlank()) args.addAll(listOf("-metadata", "genre=${cue.genre}"))
        args.add(outputFlacPath)
        return args
    }
}

class CueSplitEngine(private val context: Context) {

    fun checkEngines(): SplitEngineStatus {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        fun find(name: String): String? {
            val f = File(libDir, name)
            return if (f.exists() && f.canExecute()) f.absolutePath else null
        }
        return SplitEngineStatus(
            ffmpegPath = find("libffmpeg.so"),
            metaflacPath = find("libmetaflac.so")
        )
    }

    private fun exec(args: List<String>, workDir: File): Pair<Int, String> {
        val pb = ProcessBuilder(args).directory(workDir).redirectErrorStream(true)
        val proc = pb.start()
        val out = proc.inputStream.bufferedReader().use { it.readText() }
        return proc.waitFor() to out
    }

    suspend fun runSplit(
        masterImage: File,
        parsedCue: ParsedCueSheet,
        coverFile: File?,
        config: SplitConfig,
        workDir: File,
        onLog: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): SplitResult = withContext(Dispatchers.IO) {
        val engines = checkEngines()
        if (!engines.ready) {
            onLog("[ERROR] Native ARM64 engines (libffmpeg.so / libmetaflac.so) not found.")
            return@withContext SplitResult(false, 0, "Engines missing")
        }
        if (parsedCue.tracks.isEmpty()) {
            onLog("[ERROR] Parsed CUE sheet has 0 tracks.")
            return@withContext SplitResult(false, 0, "No tracks in CUE")
        }

        val ffmpeg = engines.ffmpegPath!!
        val metaflac = engines.metaflacPath!!
        val outFiles = mutableListOf<File>()

        onLog("[INFO] Album: ${parsedCue.albumArtist} — ${parsedCue.albumTitle} (${parsedCue.tracks.size} tracks, ${parsedCue.encodingDetected})")
        parsedCue.tracks.forEachIndexed { idx, track ->
            onProgress(0.10f + 0.72f * (idx.toFloat() / parsedCue.tracks.size))
            val outFlac = File(workDir, track.safeFileName)
            onLog("[${idx + 1}/${parsedCue.tracks.size}] ${track.safeFileName} (@ ${track.startSecondsFormatted}s)")
            val args = CueSplitCommandBuilder.buildTrackSliceArgs(
                ffmpegBin = ffmpeg,
                masterImagePath = masterImage.absolutePath,
                outputFlacPath = outFlac.absolutePath,
                track = track,
                cue = parsedCue,
                config = config
            )
            val (code, output) = exec(args, workDir)
            if (code != 0) {
                onLog("[ERROR] FFmpeg exit $code on track ${track.number}: ${output.takeLast(250)}")
                return@withContext SplitResult(false, outFiles.size, "Failed on track ${track.number}")
            }
            outFiles.add(outFlac)
        }

        onProgress(0.85f)
        val paths = outFiles.map { it.absolutePath }

        if (config.stripGhostCueSheet) {
            onLog("[META] Removing ghost CUESHEET tags...")
            exec(listOf(metaflac, "--remove-tag=CUESHEET", "--remove", "--block-type=CUESHEET") + paths, workDir)
        }

        if (config.embedCoverArt && coverFile != null && coverFile.isFile) {
            onLog("[ART] Stripping old PICTURE blocks & embedding ${coverFile.name}...")
            exec(listOf(metaflac, "--remove", "--block-type=PICTURE", "--dont-use-padding") + paths, workDir)
            exec(listOf(metaflac, "--import-picture-from=${coverFile.absolutePath}") + paths, workDir)
        }

        var rgLogText: String? = null
        if (config.applyReplayGain) {
            onLog("[RG] Scanning Track & Album ReplayGain 2.0 via metaflac...")
            exec(listOf(metaflac, "--remove-replay-gain") + paths, workDir)
            val (rgCode, rgOut) = exec(listOf(metaflac, "--add-replay-gain") + paths, workDir)
            if (rgCode != 0) {
                onLog("[WARN] metaflac replay-gain exit $rgCode: ${rgOut.takeLast(180)}")
            }
            if (config.exportReplayGainLog) {
                val sb = StringBuilder()
                sb.appendLine("CUE Splitter — ReplayGain & Peak Report")
                sb.appendLine("Album: ${parsedCue.albumArtist} — ${parsedCue.albumTitle}")
                sb.appendLine("------------------------------------------------------------")
                outFiles.forEach { f ->
                    val (_, tags) = exec(listOf(metaflac, "--show-tag=REPLAYGAIN_TRACK_GAIN", "--show-tag=REPLAYGAIN_TRACK_PEAK", "--show-tag=REPLAYGAIN_ALBUM_GAIN", "--show-tag=REPLAYGAIN_ALBUM_PEAK", f.absolutePath), workDir)
                    sb.appendLine(f.name)
                    tags.lines().filter { it.isNotBlank() }.forEach { sb.appendLine("  $it") }
                }
                rgLogText = sb.toString()
                File(workDir, "ReplayGain_Log.txt").writeText(rgLogText)
                onLog("[RG] Saved ReplayGain_Log.txt")
            }
        }

        onProgress(1.0f)
        onLog("[OK] Done! Split ${outFiles.size} FLAC track(s).")
        SplitResult(true, outFiles.size, "Split ${outFiles.size} tracks", rgLogText)
    }
}
