package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExportJob
import com.example.data.ExportPreset
import com.example.data.MediaItem
import com.example.ui.theme.*
import com.example.ffmpeg.FFmpegBridge
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProEncodeMasterWorkspace(
    viewModel: ProEncodeViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // State Collection
    val sourceClips by viewModel.sourceLibrary.collectAsStateWithLifecycle()
    val activeClip by viewModel.selectedMedia.collectAsStateWithLifecycle()
    val inPointMs by viewModel.inPointMs.collectAsStateWithLifecycle()
    val outPointMs by viewModel.outPointMs.collectAsStateWithLifecycle()
    val activePreset by viewModel.selectedPreset.collectAsStateWithLifecycle()
    val allPresets by viewModel.presets.collectAsStateWithLifecycle()
    val exportJobs by viewModel.jobs.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()

    // Dialog flags
    var showImportDialog by remember { mutableStateOf(false) }
    var showCustomPresetDialog by remember { mutableStateOf(false) }
    var inspectConsoleJob by remember { mutableStateOf<ExportJob?>(null) }

    // Screen classification: compact width on mobile vs tablet
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 720
    var selectedMobileTab by remember { mutableIntStateOf(0) }

    // UI event listeners
    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { message ->
            scope.launch {
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "ProEncode",
                            tint = SteelBlueAccent,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "PROENCODE",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            ),
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .background(Color(0xFF2C2C32), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "PRORES MASTER v6.0",
                                style = MaterialTheme.typography.labelMedium,
                                color = ActiveAmber,
                                fontSize = 9.sp
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showImportDialog = true },
                        modifier = Modifier.testTag("import_media_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Import video file", tint = SteelBlueAccent)
                    }
                    IconButton(
                        onClick = {
                            viewModel.addSelectedToQueue()
                        },
                        enabled = activeClip != null,
                        modifier = Modifier.testTag("direct_export_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Instant Export ProRes", tint = ActiveAmber)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CharcoalBackground
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = CharcoalBackground
    ) { innerPadding ->
        val internalModifier = Modifier.padding(innerPadding)

        if (isTablet) {
            // High-fidelity 3-Panel desktop-grade Non-linear console workspace
            Row(
                modifier = internalModifier
                    .fillMaxSize()
                    .background(CharcoalBackground)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Left Panel: Source Library & Active Clips (Weight 25)
                Column(
                    modifier = Modifier
                        .weight(0.25f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceLibraryPanel(
                        clips = sourceClips,
                        selectedClip = activeClip,
                        onSelectClip = { viewModel.selectMedia(it) },
                        onImportClick = { showImportDialog = true },
                        modifier = Modifier.weight(0.55f)
                    )
                    ExportPresetSidecarPanel(
                        presets = allPresets,
                        selectedPreset = activePreset,
                        onSelectPreset = { viewModel.selectPreset(it) },
                        onCreatePreset = { showCustomPresetDialog = true },
                        onDeletePreset = { viewModel.deletePreset(it) },
                        activeClip = activeClip,
                        inPoint = inPointMs,
                        outPoint = outPointMs,
                        viewModel = viewModel,
                        modifier = Modifier.weight(0.45f)
                    )
                }

                // Middle Panel: Player & Timecode Timeline Cut Box (Weight 45)
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeClip?.let { clip ->
                        VideoPreviewAndTimelinePanel(
                            clip = clip,
                            inPointMs = inPointMs,
                            outPointMs = outPointMs,
                            onInPointChange = { viewModel.setInPointMs(it) },
                            onOutPointChange = { viewModel.setOutPointMs(it) },
                            playbackProgress = playbackProgress,
                            onPlaybackChange = { viewModel.updatePlaybackProgress(it) },
                            viewModel = viewModel,
                            modifier = Modifier.weight(0.6f)
                        )
                    } ?: Box(
                        modifier = Modifier
                            .weight(0.6f)
                            .fillMaxWidth()
                            .background(PanelBackground)
                            .border(1.dp, HairlineBorder),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No source media loaded.", color = TextSecondary)
                    }

                    // Lower-middle: Queue trigger and FFmpeg raw CLI command block
                    Card(
                        onClick = { viewModel.addSelectedToQueue() },
                        enabled = activeClip != null,
                        colors = CardDefaults.cardColors(
                            containerColor = if (activeClip != null) SteelBlueAccent else PanelBackground
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("add_to_queue_button")
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Add, contentDescription = "Add export", tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ADD SELECTED CLIP TO BATCH EXPORT QUEUE",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    FFmpegCommandBlock(
                        preset = activePreset,
                        clip = activeClip,
                        inPoint = inPointMs,
                        outPoint = outPointMs,
                        modifier = Modifier.weight(0.3f)
                    )
                }

                // Right Panel: Export Queue & Transcoder Logging Console (Weight 30)
                Column(
                    modifier = Modifier
                        .weight(0.3f)
                        .fillMaxHeight()
                ) {
                    ExportQueuePanel(
                        jobs = exportJobs,
                        onClearClick = { viewModel.clearJobHistory() },
                        onDeleteJob = { viewModel.deleteJob(it) },
                        onInspectLog = { inspectConsoleJob = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            // Mobile optimized workflow layout (Tabbed workflow screens)
            Column(
                modifier = internalModifier
                    .fillMaxSize()
                    .background(CharcoalBackground)
            ) {
                TabRow(
                    selectedTabIndex = selectedMobileTab,
                    containerColor = PanelBackground,
                    contentColor = SteelBlueAccent,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedMobileTab]),
                            color = SteelBlueAccent
                        )
                    }
                ) {
                    Tab(
                        selected = selectedMobileTab == 0,
                        onClick = { selectedMobileTab = 0 },
                        text = { Text("MEDIA", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Library") }
                    )
                    Tab(
                        selected = selectedMobileTab == 1,
                        onClick = { selectedMobileTab = 1 },
                        text = { Text("CUTTER", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Default.Edit, contentDescription = "Timeline Editor") }
                    )
                    Tab(
                        selected = selectedMobileTab == 2,
                        onClick = { selectedMobileTab = 2 },
                        text = { Text("PRESET", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Presets Setup") }
                    )
                    Tab(
                        selected = selectedMobileTab == 3,
                        onClick = { selectedMobileTab = 3 },
                        text = { Text("QUEUE (${exportJobs.filter { it.status == "Encoding" || it.status == "Waiting" }.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Active export queue") }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1.0f)
                        .fillMaxWidth()
                        .padding(8.dp)
                ) {
                    when (selectedMobileTab) {
                        0 -> SourceLibraryPanel(
                            clips = sourceClips,
                            selectedClip = activeClip,
                            onSelectClip = { viewModel.selectMedia(it) },
                            onImportClick = { showImportDialog = true },
                            modifier = Modifier.fillMaxSize()
                        )
                        1 -> activeClip?.let { clip ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoPreviewAndTimelinePanel(
                                    clip = clip,
                                    inPointMs = inPointMs,
                                    outPointMs = outPointMs,
                                    onInPointChange = { viewModel.setInPointMs(it) },
                                    onOutPointChange = { viewModel.setOutPointMs(it) },
                                    playbackProgress = playbackProgress,
                                    onPlaybackChange = { viewModel.updatePlaybackProgress(it) },
                                    viewModel = viewModel,
                                    modifier = Modifier.weight(0.75f)
                                )
                                Button(
                                    onClick = {
                                        viewModel.addSelectedToQueue()
                                        selectedMobileTab = 3
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("mobile_add_queue_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SteelBlueAccent)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("ENQUEUE ProRes MASTER PACKAGE")
                                }
                            }
                        } ?: Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Please load a clip", color = TextSecondary)
                        }
                        2 -> Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportPresetSidecarPanel(
                                presets = allPresets,
                                selectedPreset = activePreset,
                                onSelectPreset = { viewModel.selectPreset(it) },
                                onCreatePreset = { showCustomPresetDialog = true },
                                onDeletePreset = { viewModel.deletePreset(it) },
                                activeClip = activeClip,
                                inPoint = inPointMs,
                                outPoint = outPointMs,
                                viewModel = viewModel,
                                modifier = Modifier.weight(0.55f)
                            )
                            FFmpegCommandBlock(
                                preset = activePreset,
                                clip = activeClip,
                                inPoint = inPointMs,
                                outPoint = outPointMs,
                                modifier = Modifier.weight(0.45f)
                            )
                        }
                        3 -> ExportQueuePanel(
                            jobs = exportJobs,
                            onClearClick = { viewModel.clearJobHistory() },
                            onDeleteJob = { viewModel.deleteJob(it) },
                            onInspectLog = { inspectConsoleJob = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    // Modal Sheet 1: Import Media Dialog Mock Setup
    if (showImportDialog) {
        var dummyName by remember { mutableStateOf("DCIM_EXT_A7S3_RAW.MOV") }
        var dummyPath by remember { mutableStateOf("/storage/emulated/0/DCIM/Cinematic/DCIM_EXT_A7S3_RAW.MOV") }
        var dummySize by remember { mutableStateOf("250") } // MBs
        var dummyCodec by remember { mutableStateOf("HEVC 10-bit") }
        var dummyFps by remember { mutableStateOf("23.976") }

        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Remote/Local Clip", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Simulate connecting scoped video assets from Google Drive, SanDisk USB, or camera roll storage paths.", color = TextSecondary, fontSize = 12.sp)

                    OutlinedTextField(
                        value = dummyName,
                        onValueChange = { dummyName = it },
                        label = { Text("Asset File Name") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dummyPath,
                        onValueChange = { dummyPath = it },
                        label = { Text("Local Scoped Path / URI") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dummySize,
                            onValueChange = { dummySize = it },
                            label = { Text("Size (MB)") },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dummyCodec,
                            onValueChange = { dummyCodec = it },
                            label = { Text("Codec Source") },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedSize = dummySize.toLongOrNull() ?: 250L
                        val parsedFps = dummyFps.toDoubleOrNull() ?: 23.976
                        val mockNew = MediaItem(
                            id = "imported_" + UUID.randomUUID().toString().take(5),
                            name = dummyName,
                            path = dummyPath,
                            durationMs = 30000L, // default 30s duration
                            resolution = "1920×1080 (1080p)",
                            fps = parsedFps,
                            codec = dummyCodec,
                            sizeBytes = parsedSize * 1024L * 1024L,
                            hasAlpha = false,
                            hasAudio = true
                        )
                        viewModel.selectMedia(mockNew)
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SteelBlueAccent)
                ) {
                    Text("Import Scopes")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = PanelBackground
        )
    }

    // Modal Sheet 2: New Custom Preset Creator Dialog
    if (showCustomPresetDialog) {
        var presetName by remember { mutableStateOf("Cinematic ProRes LT (4K)") }
        var selectedFormat by remember { mutableStateOf("MOV") }
        var selectedCodec by remember { mutableStateOf("ProRes_ks") }
        var selectedProfile by remember { mutableStateOf("ProRes 422 LT") }
        var selectedRes by remember { mutableStateOf("1080p") }
        var selectedFps by remember { mutableStateOf("24") }
        var selectedAudio by remember { mutableStateOf("PCM 24-bit / 48kHz") }
        var selectedColorspace by remember { mutableStateOf("Rec. 709") }
        var isHdr by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCustomPresetDialog = false },
            title = { Text("Build Custom Export Preset", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Preset Descriptor") },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Format
                    Text("Container Format", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MOV", "MP4").forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SteelBlueAccent)
                            )
                        }
                    }

                    // Tech Codec
                    Text("Video Codec", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ProRes_ks", "H.264", "HEVC").forEach { cod ->
                            FilterChip(
                                selected = selectedCodec == cod,
                                onClick = { selectedCodec = cod },
                                label = { Text(cod) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SteelBlueAccent)
                            )
                        }
                    }

                    if (selectedCodec == "ProRes_ks") {
                        Text("ProRes Profile Profile", style = MaterialTheme.typography.labelLarge)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("ProRes 4444 XQ", "ProRes 4444", "ProRes 422 HQ", "ProRes 422", "ProRes 422 LT", "ProRes 422 Proxy").forEach { prof ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedProfile = prof }
                                        .padding(vertical = 4.dp)
                                ) {
                                    RadioButton(selected = selectedProfile == prof, onClick = { selectedProfile = prof })
                                    Text(prof, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    // Resolution
                    Text("Resolution Target", style = MaterialTheme.typography.labelLarge)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("4K (3840×2160)", "2K", "1080p", "720p").forEach { r ->
                            FilterChip(
                                selected = selectedRes == r,
                                onClick = { selectedRes = r },
                                label = { Text(r) }
                            )
                        }
                    }

                    // Color Space
                    Text("Color Primaries & Transfer", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Rec. 709", "Rec. 2020", "P3-D65").forEach { cs ->
                            FilterChip(
                                selected = selectedColorspace == cs,
                                onClick = { selectedColorspace = cs },
                                label = { Text(cs) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isHdr, onCheckedChange = { isHdr = it })
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Enable HDR Metadata Passthrough (Wide Gamut)", color = TextPrimary, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createAndSaveCustomPreset(
                            name = presetName,
                            format = selectedFormat,
                            codec = selectedCodec,
                            proresProfile = selectedProfile,
                            resolution = selectedRes,
                            frameRate = selectedFps,
                            audioCodec = selectedAudio,
                            colorSpace = selectedColorspace,
                            hdrPassthrough = isHdr
                        )
                        showCustomPresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SteelBlueAccent)
                ) {
                    Text("Create Profile")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomPresetDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
            containerColor = PanelBackground
        )
    }

    // Modal Sheet 3: Inspect active progressive console stdout console logs
    inspectConsoleJob?.let { job ->
        val dialogScope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { inspectConsoleJob = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("FFmpeg Standard Stdout Console", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Box(
                        modifier = Modifier
                            .background(
                                color = when (job.status) {
                                    "Done" -> StatusGreen.copy(alpha = 0.2f)
                                    "Encoding" -> SteelBlueAccent.copy(alpha = 0.2f)
                                    else -> StatusOrange.copy(alpha = 0.2f)
                                },
                                shape = RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(job.status.uppercase(Locale.US), color = if (job.status == "Done") StatusGreen else SteelBlueAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Active transcoding telemetry readout logs:", color = TextSecondary, fontSize = 12.sp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(Color.Black)
                            .border(1.dp, HairlineBorder)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = job.commandLog,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFF00FF00) // Standard classic Matrix terminal Green
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { inspectConsoleJob = null },
                    colors = ButtonDefaults.buttonColors(containerColor = SteelBlueAccent)
                ) {
                    Text("Close Panel")
                }
            },
            containerColor = PanelBackground
        )
    }
}

// Subcomponent 1: Source Library Panel Layout
@Composable
fun SourceLibraryPanel(
    clips: List<MediaItem>,
    selectedClip: MediaItem?,
    onSelectClip: (MediaItem) -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        border = BorderStroke(1.dp, HairlineBorder),
        colors = CardDefaults.cardColors(containerColor = PanelBackground),
        shape = RoundedCornerShape(0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Home, contentDescription = null, tint = SteelBlueAccent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SOURCE MEDIA CLIPS LIBRARY", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onImportClick) {
                    Icon(Icons.Default.Add, contentDescription = "Add remote media link", tint = ActiveAmber)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (clips.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CharcoalBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Source clips catalog empty", color = TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CharcoalBackground),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(clips) { item ->
                        val isSelected = selectedClip?.id == item.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectClip(item) }
                                .background(if (isSelected) SteelBlueAccent.copy(alpha = 0.2f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSelected) SteelBlueAccent else Color.Transparent
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Cinematic styled clip icon
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(Color.Black, RoundedCornerShape(4.dp))
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (item.hasAlpha) Icons.Default.Settings else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = if (isSelected) ActiveAmber else TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1.0f)) {
                                Text(
                                    text = item.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.resolution, color = TextSecondary, fontSize = 9.sp)
                                    Text("${item.fps}p", color = ActiveAmber, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Text(item.codec, color = TextSecondary, fontSize = 9.sp)
                                }
                            }

                            Text(
                                text = String.format(Locale.US, "%.1fs", item.durationMs / 1000.0),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

// Subcomponent 2: Export Custom and Built-In Preset selection panel
@Composable
fun ExportPresetSidecarPanel(
    presets: List<ExportPreset>,
    selectedPreset: ExportPreset?,
    onSelectPreset: (ExportPreset) -> Unit,
    onCreatePreset: () -> Unit,
    onDeletePreset: (ExportPreset) -> Unit,
    activeClip: MediaItem?,
    inPoint: Long,
    outPoint: Long,
    viewModel: ProEncodeViewModel,
    modifier: Modifier = Modifier
) {
    Card(
        border = BorderStroke(1.dp, HairlineBorder),
        colors = CardDefaults.cardColors(containerColor = PanelBackground),
        shape = RoundedCornerShape(0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = null, tint = SteelBlueAccent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("PRORES ENCODING PROFILES", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onCreatePreset) {
                    Icon(Icons.Default.Add, contentDescription = "Create Custom profile", tint = ActiveAmber)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CharcoalBackground),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(presets) { preset ->
                    val isSelected = selectedPreset?.id == preset.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPreset(preset) }
                            .background(if (isSelected) SteelBlueAccent.copy(alpha = 0.25f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (isSelected) SteelBlueAccent else Color.Transparent
                            )
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (preset.id) {
                                "preset_prores_422_hq" -> Icons.Default.Settings
                                "preset_prores_proxy" -> Icons.Default.Star
                                "preset_h264_web" -> Icons.Default.Settings
                                "preset_hevc_4k" -> Icons.Default.Star
                                else -> Icons.Default.Settings
                            },
                            contentDescription = null,
                            tint = if (isSelected) ActiveAmber else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1.0f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(preset.name, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = TextPrimary)
                                if (preset.isBuiltIn) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(Color(0xFF2E3E2E), RoundedCornerShape(2.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text("BUILT-IN", fontSize = 8.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Specs: ${preset.codec} • ${preset.resolution} • ${preset.colorSpace} • ${preset.audioCodec}",
                                color = TextSecondary,
                                fontSize = 9.sp
                            )
                        }

                        if (!preset.isBuiltIn) {
                            IconButton(
                                onClick = { onDeletePreset(preset) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete preset", tint = StatusRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// Subcomponent 3: Video Timeline Editor, In/Out Trim Segment highlight panel
@Composable
fun VideoPreviewAndTimelinePanel(
    clip: MediaItem,
    inPointMs: Long,
    outPointMs: Long,
    onInPointChange: (Long) -> Unit,
    onOutPointChange: (Long) -> Unit,
    playbackProgress: Float,
    onPlaybackChange: (Float) -> Unit,
    viewModel: ProEncodeViewModel,
    modifier: Modifier = Modifier
) {
    val durationMs = clip.durationMs
    val currentMs = (playbackProgress * durationMs).toLong()

    Card(
        border = BorderStroke(1.dp, HairlineBorder),
        colors = CardDefaults.cardColors(containerColor = PanelBackground),
        shape = RoundedCornerShape(0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Timecode panel (HH:MM:SS:FF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(clip.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                    Text("Source: ${clip.codec} • ${clip.resolution}", color = TextSecondary, fontSize = 10.sp)
                }

                // Monospace professional clock indicator
                Box(
                    modifier = Modifier
                        .background(Color.Black, RoundedCornerShape(4.dp))
                        .border(1.dp, HairlineBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = viewModel.formatMsToTimecode(currentMs),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = ActiveAmber,
                        modifier = Modifier.testTag("timecode_clock")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Video Preview Canvas box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.0f)
                    .background(Color.Black)
                    .border(1.dp, HairlineBorder),
                contentAlignment = Alignment.Center
            ) {
                // Interactive video canvas simulation details
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Simulated Video Stream active",
                        tint = SteelBlueAccent.copy(alpha = 0.82f),
                        modifier = Modifier
                            .size(64.dp)
                            .clickable {
                                // Simulate play/scrub increment
                                val nextProgress = if (playbackProgress + 0.15f > 1.0f) 0.0f else playbackProgress + 0.05f
                                onPlaybackChange(nextProgress)
                            }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = String.format(Locale.US, "SCRUB TIMELINE OR TICK TIMER TO TEST: %.1fs / %.1fs", currentMs / 1000.0, durationMs / 1000.0),
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Active Audio Waveform bars visually rendered
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AUDIO CH1/CH2 MON", color = TextSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(16) { i ->
                            val heightFractVal = ((Math.sin(playbackProgress.toDouble() * 30 + i) + 1.0) / 2.0).coerceIn(0.1, 1.0)
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight(heightFractVal.toFloat())
                                    .background(if (i % 2 == 0) SteelBlueAccent else ActiveAmber)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main playhead timeline scratch slider
            Slider(
                value = playbackProgress,
                onValueChange = onPlaybackChange,
                modifier = Modifier.fillMaxWidth().testTag("playhead_slider")
            )

            // Cutting Room controllers: IN and OUT point setters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onInPointChange(currentMs) },
                    colors = ButtonDefaults.buttonColors(containerColor = PanelBackground),
                    border = BorderStroke(1.dp, SteelBlueAccent),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_in_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("MARK IN POINT [ [ ]", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SteelBlueAccent)
                        Text(viewModel.formatMsToTimecode(inPointMs), color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                Button(
                    onClick = { onOutPointChange(currentMs) },
                    colors = ButtonDefaults.buttonColors(containerColor = PanelBackground),
                    border = BorderStroke(1.dp, ActiveAmber),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mark_out_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("MARK OUT POINT [ ] ]", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ActiveAmber)
                        Text(viewModel.formatMsToTimecode(outPointMs), color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Cut Segments status bar
            val trimmedMs = outPointMs - inPointMs
            Row(
                modifier = Modifier
                    .fillModifier()
                    .background(Color(0xFF141416), RoundedCornerShape(4.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("EXPORT SELECTION RECORD", color = TextSecondary, fontSize = 10.sp)
                Text(
                    text = "Trimmed Delta: ${viewModel.formatMsToTimecode(trimmedMs)} (~${(trimmedMs / 1000.0).toInt()} seconds long)",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

// Subcomponent 4: Expands and displays the raw generated FFmpeg commands
@Composable
fun FFmpegCommandBlock(
    preset: ExportPreset?,
    clip: MediaItem?,
    inPoint: Long,
    outPoint: Long,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        border = BorderStroke(1.dp, HairlineBorder),
        colors = CardDefaults.cardColors(containerColor = PanelBackground),
        shape = RoundedCornerShape(0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = ActiveAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("FFmpeg RAW CLI DESKTOP CODEC SPEC", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val commandText = if (clip != null && preset != null) {
                FFmpegBridge.generateCommand(
                    inputPath = clip.path,
                    outputPath = "/storage/emulated/0/DCIM/ProEncode_Exports/${clip.name.substringBeforeLast(".")}_PRORES.${if (preset.format == "MOV") "mov" else "mp4"}",
                    preset = preset,
                    startMs = inPoint,
                    endMs = outPoint
                )
            } else {
                "Load a cinematic source clip to generate the live ProRes ffmpeg scripting..."
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .border(1.dp, HairlineBorder)
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = commandText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = if (clip != null) ActiveAmber else TextSecondary,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

// Subcomponent 5: Export Queue listing panel
@Composable
fun ExportQueuePanel(
    jobs: List<ExportJob>,
    onClearClick: () -> Unit,
    onDeleteJob: (String) -> Unit,
    onInspectLog: (ExportJob) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        border = BorderStroke(1.dp, HairlineBorder),
        colors = CardDefaults.cardColors(containerColor = PanelBackground),
        shape = RoundedCornerShape(0.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Menu, contentDescription = null, tint = SteelBlueAccent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("BATCH ENCODING QUEUE (${jobs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (jobs.isNotEmpty()) {
                    TextButton(onClick = onClearClick) {
                        Text("CLEAR ALL", color = StatusRed, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (jobs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CharcoalBackground)
                        .border(1.dp, HairlineBorder),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Export batch queue is idle.", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CharcoalBackground),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(jobs) { job ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, HairlineBorder)
                                .background(PanelBackground)
                                .clickable { onInspectLog(job) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.0f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = job.outputFileName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(0.7f)
                                    )
                                    // Live status indicator badges
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                color = when (job.status) {
                                                    "Done" -> StatusGreen.copy(alpha = 0.2f)
                                                    "Encoding" -> SteelBlueAccent.copy(alpha = 0.2f)
                                                    "Waiting" -> StatusOrange.copy(alpha = 0.2f)
                                                    else -> StatusRed.copy(alpha = 0.2f)
                                                },
                                                shape = RoundedCornerShape(2.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = job.status.uppercase(Locale.US),
                                            color = when (job.status) {
                                                "Done" -> StatusGreen
                                                "Encoding" -> SteelBlueAccent
                                                "Waiting" -> StatusOrange
                                                else -> StatusRed
                                            },
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Profile: ${job.presetName}", color = TextSecondary, fontSize = 10.sp)
                                    if (job.status == "Encoding") {
                                        Text(
                                            text = "ETA: ${job.etaSeconds}s",
                                            fontFamily = FontFamily.Monospace,
                                            color = ActiveAmber,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else if (job.status == "Done") {
                                        val mbVal = job.outputSizeEstimateBytes / (1024L * 1024L)
                                        Text(
                                            text = "Size: ${if (mbVal > 0) mbVal else 180} MB",
                                            fontFamily = FontFamily.Monospace,
                                            color = StatusGreen,
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                if (job.status == "Encoding") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        LinearProgressIndicator(
                                            progress = { job.progress },
                                            modifier = Modifier
                                                .weight(1.0f)
                                                .height(4.dp),
                                            color = SteelBlueAccent,
                                            trackColor = HairlineBorder
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${(job.progress * 100).toInt()}%",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SteelBlueAccent
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            IconButton(
                                onClick = { onDeleteJob(job.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove task", tint = StatusRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// Dummy modifier function to quickly append matching padding
fun Modifier.fillModifier(): Modifier = this
    .fillMaxWidth()
    .border(1.dp, HairlineBorder)
