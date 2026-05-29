package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.ExportJob
import com.example.data.ExportPreset
import com.example.data.EncoderRepository
import com.example.data.MediaItem
import com.example.data.database.AppDatabase
import com.example.ffmpeg.FFmpegBridge
import com.example.ffmpeg.EncoderWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

class ProEncodeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: EncoderRepository
    private val workManager = WorkManager.getInstance(application)

    // Flow listings from Room database SQLite
    val presets = MutableStateFlow<List<ExportPreset>>(emptyList())
    val jobs = MutableStateFlow<List<ExportJob>>(emptyList())

    // UI state flows
    private val _selectedMedia = MutableStateFlow<MediaItem?>(null)
    val selectedMedia: StateFlow<MediaItem?> = _selectedMedia.asStateFlow()

    // Trimming State (In / Out millisecond markers)
    private val _inPointMs = MutableStateFlow(0L)
    val inPointMs: StateFlow<Long> = _inPointMs.asStateFlow()

    private val _outPointMs = MutableStateFlow(0L)
    val outPointMs: StateFlow<Long> = _outPointMs.asStateFlow()

    private val _selectedPreset = MutableStateFlow<ExportPreset?>(null)
    val selectedPreset: StateFlow<ExportPreset?> = _selectedPreset.asStateFlow()

    // Current timeline playhead position (for dynamic timecode readout)
    private val _playbackProgress = MutableStateFlow(0.0f) // 0.0 to 1.0
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    // Prepopulated professional clips for high-fidelity interactive prototyping
    private val _sourceLibrary = MutableStateFlow<List<MediaItem>>(emptyList())
    val sourceLibrary: StateFlow<List<MediaItem>> = _sourceLibrary.asStateFlow()

    // Event logs to show messages
    private val _uiEvents = MutableSharedFlow<String>()
    val uiEvents: SharedFlow<String> = _uiEvents.asSharedFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = EncoderRepository(database.dao())

        // Initial library seeding
        _sourceLibrary.value = listOf(
            MediaItem(
                id = "clip_revelation",
                name = "A7S3_REVELATION_60P.MOV",
                path = "/storage/emulated/0/DCIM/Cinematic/A7S3_REVELATION_60P.MOV",
                durationMs = 28500L, // 28.5 seconds
                resolution = "3840×2160 (4K)",
                fps = 59.94,
                codec = "HEVC 10-bit 420",
                sizeBytes = 184510000L, // 184.5 MBs
                hasAlpha = false,
                hasAudio = true
            ),
            MediaItem(
                id = "clip_phantom_water",
                name = "PHNTM_BURST_WATER_120.MP4",
                path = "/storage/emulated/0/DCIM/Cinematic/PHNTM_BURST_WATER_120.MP4",
                durationMs = 45000L, // 45 seconds
                resolution = "2048×1080 (2K Slow)",
                fps = 119.88,
                codec = "H.264 High Profile",
                sizeBytes = 328000000L, // 328 MBs
                hasAlpha = false,
                hasAudio = false
            ),
            MediaItem(
                id = "clip_studio_reveal",
                name = "STUDIO_RGB_TRANSLENT.MOV",
                path = "/storage/emulated/0/DCIM/Cinematic/STUDIO_RGB_TRANSLENT.MOV",
                durationMs = 12000L, // 12 seconds
                resolution = "1920×1080 (1080p)",
                fps = 23.976,
                codec = "ProRes 4444 (Alpha)",
                sizeBytes = 95200000L, // 95.2 MBs
                hasAlpha = true,
                hasAudio = true
            ),
            MediaItem(
                id = "clip_drone_gorge",
                name = "MAVIC3_VALLEY_GORGE.MP4",
                path = "/storage/emulated/0/DCIM/Cinematic/MAVIC3_VALLEY_GORGE.MP4",
                durationMs = 54200L, // 54.2 seconds
                resolution = "3840×2160 (4K)",
                fps = 29.97,
                codec = "HEVC 10-bit",
                sizeBytes = 412000000L, // 412 MBs
                hasAlpha = false,
                hasAudio = true
            )
        )

        // Seed presets
        repository.prepopulateDefaultPresets(viewModelScope)

        // Collect presets
        viewModelScope.launch {
            repository.allPresets.collectLatest { list ->
                presets.value = list
                if (_selectedPreset.value == null && list.isNotEmpty()) {
                    _selectedPreset.value = list.firstOrNull { it.id == "preset_prores_422_hq" } ?: list.first()
                }
            }
        }

        // Collect jobs DB
        viewModelScope.launch {
            repository.allJobs.collectLatest { list ->
                jobs.value = list
            }
        }

        // Default item
        _selectedMedia.value = _sourceLibrary.value.first()
        _outPointMs.value = _sourceLibrary.value.first().durationMs
    }

    fun selectMedia(item: MediaItem) {
        _selectedMedia.value = item
        _inPointMs.value = 0L
        _outPointMs.value = item.durationMs
        _playbackProgress.value = 0.0f
        viewModelScope.launch {
            _uiEvents.emit("Loaded source: ${item.name}")
        }
    }

    fun setInPointMs(ms: Long) {
        val cleanMs = ms.coerceIn(0L, _outPointMs.value - 100L)
        _inPointMs.value = cleanMs
        // If playhead behind In Point, adjust progress
        val duration = _selectedMedia.value?.durationMs ?: 1L
        if (_playbackProgress.value * duration < cleanMs) {
            _playbackProgress.value = cleanMs.toFloat() / duration
        }
    }

    fun setOutPointMs(ms: Long) {
        val duration = _selectedMedia.value?.durationMs ?: 1000L
        val cleanMs = ms.coerceIn(_inPointMs.value + 100L, duration)
        _outPointMs.value = cleanMs
        // If playhead past Out Point, adjust progress
        if (_playbackProgress.value * duration > cleanMs) {
            _playbackProgress.value = cleanMs.toFloat() / duration
        }
    }

    fun updatePlaybackProgress(progress: Float) {
        _playbackProgress.value = progress.coerceIn(0.0f, 1.0f)
    }

    fun selectPreset(preset: ExportPreset) {
        _selectedPreset.value = preset
        viewModelScope.launch {
            _uiEvents.emit("Switched preset to: ${preset.name}")
        }
    }

    fun createAndSaveCustomPreset(
        name: String,
        format: String,
        codec: String,
        proresProfile: String,
        resolution: String,
        frameRate: String,
        audioCodec: String,
        colorSpace: String,
        hdrPassthrough: Boolean
    ) {
        viewModelScope.launch {
            val isProRes = codec.contains("ProRes")
            val cleanPreset = ExportPreset(
                id = "custom_" + UUID.randomUUID().toString().take(6),
                name = name,
                isBuiltIn = false,
                format = format,
                codec = if (isProRes) "ProRes_ks" else codec,
                proresProfile = if (isProRes) proresProfile else "N/A",
                resolution = resolution,
                frameRate = frameRate,
                audioCodec = audioCodec,
                colorSpace = colorSpace,
                hdrPassthrough = hdrPassthrough,
                iconName = "settings"
            )
            repository.insertPreset(cleanPreset)
            _selectedPreset.value = cleanPreset
            _uiEvents.emit("Created custom preset: $name")
        }
    }

    fun deletePreset(preset: ExportPreset) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            repository.deletePreset(preset)
            _selectedPreset.value = presets.value.first { it.isBuiltIn }
            _uiEvents.emit("Deleted custom preset: ${preset.name}")
        }
    }

    fun addSelectedToQueue() {
        val media = selectedMedia.value ?: return
        val preset = selectedPreset.value ?: return

        viewModelScope.launch {
            val extension = if (preset.format == "MOV") "mov" else "mp4"
            val baseName = media.name.substringBeforeLast(".")
            val outputName = String.format(
                Locale.US,
                "%s_PRORES_EXPORT_%s.%s",
                baseName,
                preset.proresProfile.replace(" ", "_"),
                extension
            )

            // Estimate output sizes
            val durationTrimmedMs = _outPointMs.value - _inPointMs.value
            val mbps = preset.getEstimatedBitrateMbps()
            val sizeEstBytes = (durationTrimmedMs / 1000L) * (mbps * 1024L * 1024L / 8L)

            val rawCommand = FFmpegBridge.generateCommand(
                inputPath = media.path,
                outputPath = "/storage/emulated/0/DCIM/ProEncode_Exports/$outputName",
                preset = preset,
                startMs = _inPointMs.value,
                endMs = _outPointMs.value
            )

            val newJob = ExportJob(
                id = UUID.randomUUID().toString().take(8),
                sourceName = media.name,
                sourcePath = media.path,
                sourceCodec = media.codec,
                sourceDurationMs = durationTrimmedMs,
                presetName = preset.name,
                outputFileName = outputName,
                status = "Waiting",
                progress = 0.0f,
                etaSeconds = 0,
                startTimeMs = System.currentTimeMillis(),
                errorDetails = null,
                commandLog = "Job initialized in background batch stack.\nGenerated CLI specs:\n$rawCommand\n",
                outputSizeEstimateBytes = sizeEstBytes
            )

            repository.insertJob(newJob)
            _uiEvents.emit("Enqueued: $outputName")

            // Enqueue inside systemic WorkManager
            val workRequest = OneTimeWorkRequestBuilder<EncoderWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(EncoderWorker.KEY_JOB_ID, newJob.id)
                        .build()
                )
                .build()

            workManager.enqueue(workRequest)
        }
    }

    fun clearJobHistory() {
        viewModelScope.launch {
            repository.clearAllJobs()
            _uiEvents.emit("Export history cleared")
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            repository.deleteJobById(jobId)
            _uiEvents.emit("Removed job from records")
        }
    }

    // Helper: milliseconds -> HH:MM:SS:FF
    fun formatMsToTimecode(ms: Long): String {
        val totalSec = ms / 1000
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        val frames = ((ms % 1000) * 30 / 1000).toInt() // assume standard 30fps readout
        return String.format(Locale.US, "%02d:%02d:%02d:%02d", hours, minutes, seconds, frames)
    }
}
