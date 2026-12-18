package com.audiotools.cuesplitter

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale

data class CueTrack(
    val number: String,
    val title: String,
    val performer: String,
    val startMs: Long,
    val durationMs: Long?
) {
    val startSecondsFormatted: String
        get() = formatMs(startMs)

    val durationSecondsFormatted: String?
        get() = durationMs?.let { formatMs(it) }

    val safeFileName: String
        get() {
            val clean = title.replace(Regex("""[/\\:*?"<>|]"""), "").replace(Regex("\\s+"), " ").trim().ifEmpty { "Track $number" }
            return "$number - $clean.flac"
        }

    companion object {
        fun formatMs(ms: Long): String {
            val safe = ms.coerceAtLeast(0L)
            val sec = safe / 1000L
            val frac = safe % 1000L
            return String.format(Locale.US, "%d.%03d", sec, frac)
        }
    }
}

data class ParsedCueSheet(
    val albumArtist: String,
    val albumTitle: String,
    val date: String = "",
    val genre: String = "",
    val encodingDetected: String = "UTF-8",
    val tracks: List<CueTrack>
)

object CueSheetParser {
    private val performerRegex = Regex("""^PERFORMER\s+"([^"]+)"""")
    private val titleRegex = Regex("""^TITLE\s+"([^"]+)"""")
    private val remDateRegex = Regex("""^REM\s+DATE\s+"?([^"\r\n]+)"?""", RegexOption.IGNORE_CASE)
    private val remGenreRegex = Regex("""^REM\s+GENRE\s+"?([^"\r\n]+)"?""", RegexOption.IGNORE_CASE)
    private val trackRegex = Regex("""^TRACK\s+(\d+)\s+AUDIO""")
    private val index01Regex = Regex("""^INDEX\s+01\s+(\d+):(\d+):(\d+)""")

    /**
     * Decodes raw .cue bytes with automatic UTF-8 BOM, strict UTF-8, and Windows-1251 (CP1251)
     * Cyrillic fallback — essential for Russian Hi-Fi lossless archives.
     */
    fun decodeCueBytes(bytes: ByteArray): Pair<String, String> {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8 BOM"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to "UTF-16LE"
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to "UTF-16BE"
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val text = decoder.decode(ByteBuffer.wrap(bytes)).toString()
            text to "UTF-8"
        } catch (_: Exception) {
            val cp1251 = Charset.forName("windows-1251")
            String(bytes, cp1251) to "Windows-1251 (Cyrillic)"
        }
    }

    fun parseBytes(bytes: ByteArray): ParsedCueSheet {
        val (text, encoding) = decodeCueBytes(bytes)
        return parse(text, encoding)
    }

    fun parse(content: String, encodingDetected: String = "UTF-8"): ParsedCueSheet {
        var albumArtist = ""
        var albumTitle = ""
        var date = ""
        var genre = ""
        var currentTrackNum: String? = null

        val trackOrder = mutableListOf<String>()
        val trackTitles = mutableMapOf<String, String>()
        val trackPerformers = mutableMapOf<String, String>()
        val trackStartsMs = mutableMapOf<String, Long>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.replace("\r", "").trimStart()
            remDateRegex.find(line)?.let { m ->
                if (currentTrackNum == null) date = m.groupValues[1].trim()
                return@forEach
            }
            remGenreRegex.find(line)?.let { m ->
                if (currentTrackNum == null) genre = m.groupValues[1].trim()
                return@forEach
            }
            performerRegex.find(line)?.let { m ->
                val value = m.groupValues[1]
                if (currentTrackNum == null) albumArtist = value
                else trackPerformers[currentTrackNum!!] = value
                return@forEach
            }
            titleRegex.find(line)?.let { m ->
                val value = m.groupValues[1]
                if (currentTrackNum == null) albumTitle = value
                else trackTitles[currentTrackNum!!] = value
                return@forEach
            }
            trackRegex.find(line)?.let { m ->
                val num = String.format(Locale.US, "%02d", m.groupValues[1].toInt())
                currentTrackNum = num
                trackOrder.add(num)
                return@forEach
            }
            index01Regex.find(line)?.let { m ->
                val num = currentTrackNum ?: return@forEach
                val mins = m.groupValues[1].toLong()
                val secs = m.groupValues[2].toLong()
                val frames = m.groupValues[3].toLong()
                // Exact 75fps CDDA millisecond math
                val totalMs = (mins * 60_000L) + (secs * 1_000L) + (frames * 1_000L / 75L)
                trackStartsMs[num] = totalMs
            }
        }

        val validNums = trackOrder.filter { trackStartsMs.containsKey(it) }
        val tracks = validNums.mapIndexed { idx, num ->
            val start = trackStartsMs[num] ?: 0L
            val dur = if (idx + 1 < validNums.size) {
                val nextStart = trackStartsMs[validNums[idx + 1]] ?: start
                (nextStart - start).coerceAtLeast(0L)
            } else {
                null
            }
            CueTrack(
                number = num,
                title = trackTitles[num] ?: "Track $num",
                performer = trackPerformers[num] ?: albumArtist,
                startMs = start,
                durationMs = dur
            )
        }

        return ParsedCueSheet(
            albumArtist = albumArtist,
            albumTitle = albumTitle,
            date = date,
            genre = genre,
            encodingDetected = encodingDetected,
            tracks = tracks
        )
    }
}
