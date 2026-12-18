package com.audiotools.cuesplitter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class CueSplitterTest {

    @Test
    fun parse75fpsCddaMath_isExact() {
        val cue = """
            REM GENRE Jazz
            REM DATE 1959
            PERFORMER "Miles Davis"
            TITLE "Kind of Blue"
            FILE "Kind of Blue.flac" WAVE
              TRACK 01 AUDIO
                TITLE "So What"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Freddie Freeloader"
                INDEX 01 09:22:37
        """.trimIndent()

        val parsed = CueSheetParser.parse(cue)
        assertEquals("Miles Davis", parsed.albumArtist)
        assertEquals("Kind of Blue", parsed.albumTitle)
        assertEquals("1959", parsed.date)
        assertEquals("Jazz", parsed.genre)
        assertEquals(2, parsed.tracks.size)
        // 9m 22s 37f = 562000 + floor(37*1000/75) = 562493 ms
        assertEquals(562493L, parsed.tracks[1].startMs)
        assertEquals("562.493", parsed.tracks[0].durationSecondsFormatted)
    }

    @Test
    fun decodeWindows1251CyrillicCue_preservesRussianText() {
        val russianCue = """
            PERFORMER "Кино"
            TITLE "Группа крови"
              TRACK 01 AUDIO
                TITLE "Группа крови"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Закрой за мной дверь"
                INDEX 01 04:45:00
        """.trimIndent()

        val cp1251Bytes = russianCue.toByteArray(Charset.forName("windows-1251"))
        val parsed = CueSheetParser.parseBytes(cp1251Bytes)
        assertEquals("Windows-1251 (Cyrillic)", parsed.encodingDetected)
        assertEquals("Кино", parsed.albumArtist)
        assertEquals("Группа крови", parsed.albumTitle)
        assertEquals("02 - Закрой за мной дверь.flac", parsed.tracks[1].safeFileName)
    }

    @Test
    fun buildTrackSliceArgs_bitPerfectWhenHeadroomZero() {
        val cue = ParsedCueSheet("Artist", "Album", "2024", "Rock", "UTF-8", listOf(
            CueTrack("01", "Intro", "Artist", 0L, 120_000L)
        ))
        val args = CueSplitCommandBuilder.buildTrackSliceArgs(
            ffmpegBin = "libffmpeg.so",
            masterImagePath = "/tmp/album.flac",
            outputFlacPath = "/tmp/01 - Intro.flac",
            track = cue.tracks[0],
            cue = cue,
            config = SplitConfig(headroomDb = 0.0, output24Bit = false)
        )
        assertFalse(args.contains("-af"))
        assertTrue(args.contains("s16"))
    }

    @Test
    fun buildTrackSliceArgs_appliesDoublePrecisionHeadroomAnd24Bit() {
        val cue = ParsedCueSheet("Artist", "Album", "2024", "Rock", "UTF-8", listOf(
            CueTrack("01", "Intro", "Artist", 0L, 120_000L)
        ))
        val args = CueSplitCommandBuilder.buildTrackSliceArgs(
            ffmpegBin = "libffmpeg.so",
            masterImagePath = "/tmp/album.flac",
            outputFlacPath = "/tmp/01 - Intro.flac",
            track = cue.tracks[0],
            cue = cue,
            config = SplitConfig(headroomDb = -3.5, output24Bit = true)
        )
        assertTrue(args.contains("aformat=sample_fmts=dblp,volume=-3.5dB:precision=double"))
        assertTrue(args.contains("s32"))
    }
}
