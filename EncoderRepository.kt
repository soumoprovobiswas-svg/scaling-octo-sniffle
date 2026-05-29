package com.example.data

import android.content.Context
import com.example.data.database.AppDatabase
import com.example.data.database.EncoderDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EncoderRepository(private val dao: EncoderDao) {
    val allPresets: Flow<List<ExportPreset>> = dao.getAllPresets()
    val allJobs: Flow<List<ExportJob>> = dao.getAllJobs()

    suspend fun insertPreset(preset: ExportPreset) = withContext(Dispatchers.IO) {
        dao.insertPreset(preset)
    }

    suspend fun deletePreset(preset: ExportPreset) = withContext(Dispatchers.IO) {
        dao.deletePreset(preset)
    }

    suspend fun getPresetById(id: String): ExportPreset? = withContext(Dispatchers.IO) {
        dao.getPresetById(id)
    }

    suspend fun insertJob(job: ExportJob) = withContext(Dispatchers.IO) {
        dao.insertJob(job)
    }

    suspend fun updateJob(job: ExportJob) = withContext(Dispatchers.IO) {
        dao.updateJob(job)
    }

    suspend fun getJobById(id: String): ExportJob? = withContext(Dispatchers.IO) {
        dao.getJobById(id)
    }

    suspend fun clearAllJobs() = withContext(Dispatchers.IO) {
        dao.clearAllJobs()
    }

    suspend fun deleteJobById(id: String) = withContext(Dispatchers.IO) {
        dao.deleteJobById(id)
    }

    // Prepopulate some standard presets if they don't already exist
    fun prepopulateDefaultPresets(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val defaults = listOf(
                ExportPreset(
                    id = "preset_prores_422_hq",
                    name = "ProRes 422 HQ Master",
                    isBuiltIn = true,
                    format = "MOV",
                    codec = "ProRes_ks",
                    proresProfile = "ProRes 422 HQ",
                    resolution = "1080p",
                    frameRate = "23.976",
                    audioCodec = "PCM 24-bit / 48kHz",
                    colorSpace = "Rec. 709",
                    hdrPassthrough = false,
                    iconName = "gavel"
                ),
                ExportPreset(
                    id = "preset_prores_proxy",
                    name = "ProRes Proxy (Offline)",
                    isBuiltIn = true,
                    format = "MOV",
                    codec = "ProRes_ks",
                    proresProfile = "ProRes 422 Proxy",
                    resolution = "720p",
                    frameRate = "24",
                    audioCodec = "PCM 24-bit / 48kHz",
                    colorSpace = "Rec. 709",
                    hdrPassthrough = false,
                    iconName = "speed"
                ),
                ExportPreset(
                    id = "preset_h264_web",
                    name = "H.264 Web Normal",
                    isBuiltIn = true,
                    format = "MP4",
                    codec = "H.264",
                    proresProfile = "N/A",
                    resolution = "1080p",
                    frameRate = "30",
                    audioCodec = "AAC 192kbps / 48kHz",
                    colorSpace = "Rec. 709",
                    hdrPassthrough = false,
                    iconName = "public"
                ),
                ExportPreset(
                    id = "preset_hevc_4k",
                    name = "HEVC 4K Premium",
                    isBuiltIn = true,
                    format = "MOV",
                    codec = "HEVC",
                    proresProfile = "N/A",
                    resolution = "4K (3840×2160)",
                    frameRate = "60",
                    audioCodec = "PCM 24-bit / 48kHz",
                    colorSpace = "Rec. 2020",
                    hdrPassthrough = true,
                    iconName = "hdr_on"
                ),
                ExportPreset(
                    id = "preset_youtube_1080p",
                    name = "YouTube Web 1080p",
                    isBuiltIn = true,
                    format = "MP4",
                    codec = "H.264",
                    proresProfile = "N/A",
                    resolution = "1080p",
                    frameRate = "29.97",
                    audioCodec = "AAC 320kbps / 48kHz",
                    colorSpace = "Rec. 709",
                    hdrPassthrough = false,
                    iconName = "ondemand_video"
                ),
                ExportPreset(
                    id = "preset_instagram_reel",
                    name = "Instagram Reel (9:16)",
                    isBuiltIn = true,
                    format = "MP4",
                    codec = "H.264",
                    proresProfile = "N/A",
                    resolution = "1080p",
                    frameRate = "30",
                    audioCodec = "AAC 192kbps / 48kHz",
                    colorSpace = "Rec. 709",
                    hdrPassthrough = false,
                    iconName = "camera_roll"
                )
            )
            for (preset in defaults) {
                if (dao.getPresetById(preset.id) == null) {
                    dao.insertPreset(preset)
                }
            }
        }
    }
}
