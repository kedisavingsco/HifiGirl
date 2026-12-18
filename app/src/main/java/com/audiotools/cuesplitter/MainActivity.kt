package com.audiotools.cuesplitter

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private enum class BottomTab { SPLIT, LOGS, SETTINGS }

private data class DunePalette(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val accent: Color,
    val accentBlue: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val danger: Color,
    val success: Color
)

private val ArrakisNight = DunePalette(
    bg = Color(0xFF0E0C0A),
    surface = Color(0xFF191511),
    surfaceAlt = Color(0xFF241E18),
    accent = Color(0xFFD99B43),
    accentBlue = Color(0xFF4DA6FF),
    border = Color(0xFF3A2F24),
    textPrimary = Color(0xFFF3E9D7),
    textSecondary = Color(0xFFA89882),
    danger = Color(0xFFE05D44),
    success = Color(0xFF56B870)
)

private val ArrakisSandstone = DunePalette(
    bg = Color(0xFFF5EFE6),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEDE4D5),
    accent = Color(0xFFB36D1C),
    accentBlue = Color(0xFF1D6FB8),
    border = Color(0xFFD8C9B4),
    textPrimary = Color(0xFF211A13),
    textSecondary = Color(0xFF6B5C4A),
    danger = Color(0xFFC0392B),
    success = Color(0xFF2E8B57)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val prefs = remember { getSharedPreferences("cuesplitter_prefs", Context.MODE_PRIVATE) }
            val defaultLang = remember {
                val saved = prefs.getString("lang", null)
                when (saved) {
                    "ru" -> AppLang.RU
                    "en" -> AppLang.EN
                    else -> if (Locale.getDefault().language.equals("ru", ignoreCase = true)) AppLang.RU else AppLang.EN
                }
            }
            var isDark by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }
            var lang by remember { mutableStateOf(defaultLang) }
            val palette = if (isDark) ArrakisNight else ArrakisSandstone

            MaterialTheme(
                colorScheme = if (isDark) {
                    darkColorScheme(primary = palette.accent, secondary = palette.accentBlue, background = palette.bg, surface = palette.surface)
                } else {
                    lightColorScheme(primary = palette.accent, secondary = palette.accentBlue, background = palette.bg, surface = palette.surface)
                }
            ) {
                CueSplitterApp(
                    palette = palette,
                    isDark = isDark,
                    lang = lang,
                    onToggleTheme = {
                        isDark = !isDark
                        prefs.edit().putBoolean("dark_mode", isDark).apply()
                    },
                    onToggleLang = {
                        lang = if (lang == AppLang.EN) AppLang.RU else AppLang.EN
                        prefs.edit().putString("lang", lang.code).apply()
                    }
                )
            }
        }
    }
}

@Composable
private fun CueSplitterApp(
    palette: DunePalette,
    isDark: Boolean,
    lang: AppLang,
    onToggleTheme: () -> Unit,
    onToggleLang: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { CueSplitEngine(context) }
    val engineStatus = remember { engine.checkEngines() }
    val s = AppStrings.forLang(lang)

    var activeTab by remember { mutableStateOf(BottomTab.SPLIT) }
    var parsedCue by remember { mutableStateOf<ParsedCueSheet?>(null) }
    var cueName by remember { mutableStateOf<String?>(null) }
    var masterAudioUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var coverUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var outputTreeUri by remember { mutableStateOf<Uri?>(null) }
    var outputFolderName by remember { mutableStateOf<String?>(null) }

    // DSP & Archiver Options
    var headroomDb by remember { mutableDoubleStateOf(-3.5) }
    var output24Bit by remember { mutableStateOf(false) }
    var stripGhostCue by remember { mutableStateOf(true) }
    var applyReplayGain by remember { mutableStateOf(true) }
    var embedCoverArt by remember { mutableStateOf(true) }
    var exportRgLog by remember { mutableStateOf(true) }
    var threadBudget by remember { mutableStateOf(ThreadBudget.AUTO) }
    var showLicenses by remember { mutableStateOf(false) }

    // Execution state
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val logs = remember { mutableStateListOf<String>() }
    var rgLogPreview by remember { mutableStateOf<String?>(null) }

    fun loadCueFromUri(uri: Uri, name: String) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
        val parsed = CueSheetParser.parseBytes(bytes)
        parsedCue = parsed
        cueName = name
        logs.add("[CUE] $name (${parsed.tracks.size} tracks, ${parsed.encodingDetected})")
    }

    val pickCue = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadCueFromUri(uri, queryDisplayName(context, uri))
    }

    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri)
            masterAudioUri = uri to name
            logs.add("[AUDIO] $name")
        }
    }

    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = queryDisplayName(context, uri)
            coverUri = uri to name
            logs.add("[ART] $name")
        }
    }

    val pickOutputFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            outputTreeUri = uri
            outputFolderName = DocumentFile.fromTreeUri(context, uri)?.name
        }
    }

    val pickAlbumFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            outputTreeUri = treeUri
            val root = DocumentFile.fromTreeUri(context, treeUri)
            outputFolderName = root?.name
            val children = root?.listFiles()?.filter { it.isFile }.orEmpty()
            val foundCue = children.firstOrNull { it.name?.endsWith(".cue", true) == true }
            val audioExts = setOf("flac", "wav", "ape", "wv", "m4a")
            val foundAudio = children
                .filter { (it.name?.substringAfterLast('.', "")?.lowercase() ?: "") in audioExts }
                .maxByOrNull { it.length() }
            val foundCover = children.firstOrNull {
                val n = it.name?.lowercase() ?: ""
                n in setOf("cover.jpg", "cover.jpeg", "cover.png", "folder.jpg", "front.jpg", "mycover.jpg")
            } ?: children.firstOrNull {
                val n = it.name?.lowercase() ?: ""
                n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png")
            }

            foundCue?.let { loadCueFromUri(it.uri, it.name ?: "album.cue") }
            foundAudio?.let {
                masterAudioUri = it.uri to (it.name ?: "album.flac")
                logs.add("[AUDIO] ${it.name}")
            }
            foundCover?.let {
                coverUri = it.uri to (it.name ?: "cover.jpg")
                logs.add("[ART] ${it.name}")
            }
        }
    }

    fun startSplit() {
        if (isRunning) return
        val cue = parsedCue
        val audio = masterAudioUri
        if (cue == null || audio == null) {
            logs.add("[WARN] ${s.errMissingInputs}")
            return
        }
        isRunning = true
        progress = 0.05f
        logs.clear()
        rgLogPreview = null

        scope.launch {
            val workDir = SafWorkspace.createWorkDir(context)
            try {
                logs.add("[SAF] Staging ${audio.second}...")
                val stagedAudio = withContext(Dispatchers.IO) {
                    SafWorkspace.stageUri(context, audio.first, audio.second, workDir)
                }
                val stagedCover = withContext(Dispatchers.IO) {
                    coverUri?.let { (u, n) -> SafWorkspace.stageUri(context, u, n, workDir) }
                }
                if (stagedAudio == null) {
                    logs.add("[ERROR] Failed to stage audio file from SAF.")
                    return@launch
                }
                val res = engine.runSplit(
                    masterImage = stagedAudio,
                    parsedCue = cue,
                    coverFile = stagedCover,
                    config = SplitConfig(
                        headroomDb = headroomDb,
                        output24Bit = output24Bit,
                        stripGhostCueSheet = stripGhostCue,
                        applyReplayGain = applyReplayGain,
                        embedCoverArt = embedCoverArt,
                        exportReplayGainLog = exportRgLog,
                        threadBudget = threadBudget
                    ),
                    workDir = workDir,
                    onLog = { logs.add(it) },
                    onProgress = { progress = it }
                )
                rgLogPreview = res.replayGainLog
                if (res.success) {
                    val skip = buildSet {
                        add(stagedAudio.name)
                        stagedCover?.let { add(it.name) }
                    }
                    val exported = withContext(Dispatchers.IO) {
                        SafWorkspace.exportOutputs(context, workDir, outputTreeUri, skip)
                    }
                    logs.add("[SAF] Exported ${exported.count} file(s) -> ${exported.destinationLabel}")
                }
            } catch (e: Exception) {
                logs.add("[ERROR] ${e.message}")
            } finally {
                withContext(Dispatchers.IO) { SafWorkspace.cleanup(workDir) }
                isRunning = false
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = palette.bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bg)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "C U E  S P L I T T E R",
                        color = palette.accent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.6.sp
                    )
                    Text(
                        text = s.subtitle,
                        color = palette.textSecondary,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TopChip(palette, lang.badge, onClick = onToggleLang)
                    TopChip(palette, if (isDark) s.themeSand else s.themeNight, onClick = onToggleTheme)
                }
            }
        },
        bottomBar = {
            Surface(
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val tabs = listOf(
                        BottomTab.SPLIT to s.tabSplit,
                        BottomTab.LOGS to s.tabLogs,
                        BottomTab.SETTINGS to s.tabSettings
                    )
                    tabs.forEach { (tab, label) ->
                        val sel = activeTab == tab
                        Text(
                            text = label.uppercase(Locale.getDefault()),
                            color = if (sel) palette.accent else palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                            letterSpacing = 1.sp,
                            modifier = Modifier
                                .clickable { activeTab = tab }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(palette.accent, palette.accentBlue)))
                            .clickable { pickAlbumFolder.launch(null) }
                    ) {
                        Text("+", color = Color(0xFF14100C), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                BottomTab.SPLIT -> {
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = s.bannerHint,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    SectionCard(palette, s.sourceSectionTitle) {
                        Text(
                            text = cueName ?: s.noCueSelected,
                            color = if (cueName != null) palette.textPrimary else palette.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = masterAudioUri?.second ?: s.noImageSelected,
                            color = if (masterAudioUri != null) palette.textPrimary else palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Button(
                            onClick = { pickAlbumFolder.launch(null) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                        ) {
                            Text(s.pickAlbumFolder, color = Color(0xFF14100C), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pickCue.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, palette.accentBlue)
                            ) {
                                Text(s.pickCueSheet, color = palette.accentBlue, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { pickAudio.launch(arrayOf("*/*")) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Text(s.pickMasterAudio, color = palette.textPrimary, fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = { pickCover.launch(arrayOf("image/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Text("${s.pickCoverImage}: ${coverUri?.second ?: s.coverAuto}", color = palette.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    parsedCue?.let { cue ->
                        SectionCard(palette, "${s.trackPreviewTitle} (${cue.tracks.size} • ${cue.encodingDetected})") {
                            if (cue.albumArtist.isNotBlank() || cue.albumTitle.isNotBlank()) {
                                Text(
                                    text = listOf(cue.albumArtist, cue.albumTitle).filter { it.isNotBlank() }.joinToString(" — "),
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            cue.tracks.take(12).forEach { t ->
                                Text(
                                    text = "${t.number}. ${t.title}  [${t.startSecondsFormatted}s]",
                                    color = palette.textPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (cue.tracks.size > 12) {
                                Text("... +${cue.tracks.size - 12}", color = palette.textSecondary, fontSize = 11.sp)
                            }
                        }
                    }

                    SectionCard(palette, s.dspSectionTitle) {
                        Text(
                            text = String.format(Locale.US, s.headroomLabel, headroomDb),
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = headroomDb.toFloat(),
                            onValueChange = { headroomDb = (it * 2f).roundToInt() / 2.0 },
                            valueRange = -6.0f..0.0f,
                            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                        )
                        Text(s.headroomBitPerfectHint, color = palette.textSecondary, fontSize = 11.sp)
                        ToggleRow(palette, s.output24Bit, output24Bit) { output24Bit = it }
                        ToggleRow(palette, s.stripGhostCue, stripGhostCue) { stripGhostCue = it }
                    }

                    SectionCard(palette, s.postProcessTitle) {
                        ToggleRow(palette, s.applyReplayGain, applyReplayGain) { applyReplayGain = it }
                        ToggleRow(palette, s.embedCoverArt, embedCoverArt) { embedCoverArt = it }
                        ToggleRow(palette, s.exportRgLog, exportRgLog) { exportRgLog = it }
                    }

                    Button(
                        onClick = { startSplit() },
                        enabled = !isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent)
                    ) {
                        Text(
                            text = if (isRunning) s.runningBtn else s.runSplitBtn,
                            color = Color(0xFF14100C),
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp
                        )
                    }

                    if (isRunning || progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = palette.accent,
                            trackColor = palette.surfaceAlt
                        )
                    }

                    if (logs.isNotEmpty()) {
                        SectionCard(palette, s.liveOutputTitle) {
                            logs.takeLast(40).forEach { line ->
                                Text(line, color = palette.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                        }
                    }
                }

                BottomTab.LOGS -> {
                    SectionCard(palette, s.liveOutputTitle) {
                        OutlinedButton(onClick = { logs.clear(); rgLogPreview = null }) {
                            Text(s.clearLogs, color = palette.danger, fontSize = 11.sp)
                        }
                        if (logs.isEmpty()) {
                            Text(s.logsEmpty, color = palette.textSecondary, fontSize = 12.sp)
                        } else {
                            logs.forEach { line ->
                                Text(line, color = palette.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                        }
                    }
                    rgLogPreview?.let { preview ->
                        SectionCard(palette, s.rgPreviewTitle) {
                            Text(preview, color = palette.textPrimary, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                    }
                }

                BottomTab.SETTINGS -> {
                    SectionCard(palette, s.safCardTitle) {
                        Text(s.safCardBody, color = palette.success, fontSize = 12.sp)
                        Text("${s.outputDestLabel}: ${outputFolderName ?: s.outputAutoLabel}", color = palette.textSecondary, fontSize = 11.sp)
                        OutlinedButton(
                            onClick = { pickOutputFolder.launch(null) },
                            border = BorderStroke(1.dp, palette.accent)
                        ) {
                            Text(s.chooseOutputFolder, color = palette.accent, fontSize = 12.sp)
                        }
                    }

                    SectionCard(palette, s.cpuSectionTitle) {
                        Text(s.cpuHint, color = palette.textSecondary, fontSize = 11.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ThreadBudget.entries.forEach { tb ->
                                val sel = threadBudget == tb
                                Surface(
                                    color = if (sel) palette.accent else palette.surfaceAlt,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (sel) palette.accent else palette.border),
                                    modifier = Modifier.clickable { threadBudget = tb }
                                ) {
                                    Text(
                                        text = if (lang == AppLang.RU) tb.labelRu else tb.labelEn,
                                        color = if (sel) Color(0xFF14100C) else palette.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    SectionCard(palette, s.enginesTitle) {
                        EngineRow(palette, "FFmpeg 7.1.1 (libffmpeg.so)", engineStatus.ffmpegPath != null, s)
                        EngineRow(palette, "FLAC 1.4.3 metaflac (libmetaflac.so)", engineStatus.metaflacPath != null, s)
                    }

                    SectionCard(palette, s.licensesTitle) {
                        Text(s.licensesSummary, color = palette.textSecondary, fontSize = 11.sp)
                        OutlinedButton(onClick = { showLicenses = !showLicenses }, border = BorderStroke(1.dp, palette.border)) {
                            Text(if (showLicenses) s.hideLicenses else s.showLicenses, color = palette.accent, fontSize = 12.sp)
                        }
                        if (showLicenses) {
                            Text(
                                text = "• FFmpeg 7.1.1 + libsoxr 0.1.3 — LGPL-2.1-or-later\n• FLAC 1.4.3 metaflac — GPL-2.0 / BSD-3-Clause\n• Kotlin, Coroutines, Compose & AndroidX — Apache-2.0\n• CUE Splitter App — GPL-2.0-or-later",
                                color = palette.textPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TopChip(palette: DunePalette, text: String, onClick: () -> Unit) {
    Surface(
        color = palette.surfaceAlt,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            color = palette.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SectionCard(palette: DunePalette, title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            content()
        }
    }
}

@Composable
private fun ToggleRow(palette: DunePalette, label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF14100C), checkedTrackColor = palette.accent)
        )
    }
}

@Composable
private fun EngineRow(palette: DunePalette, name: String, ready: Boolean, s: UiStrings) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, color = palette.textPrimary, fontSize = 12.sp)
        Text(if (ready) s.engineBundled else s.engineMissing, color = if (ready) palette.success else palette.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx)
        }
    }
    return uri.lastPathSegment ?: "Selected File"
}
