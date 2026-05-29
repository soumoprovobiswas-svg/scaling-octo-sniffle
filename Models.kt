package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.Serializable

// Domain Model representing a video in the source library
data class MediaItem(
    val id: String,
    val name: String,
    val path: String,
    val durationMs: Long,
    val resolution: String,
    val fps: Double,
    val codec: String, // e.g. "H.264", "HEVC", "ProRes 422 HQ", "ProRes 4444"
    val sizeBytes: Long,
    val hasAlpha: Boolean = false,
    val hasAudio: Boolean = true,
    val thumbnailUri: String? = null
) : Serializable

// Segments for timelines
data class TimeSegment(
    val id: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val isKeyframeSafe: Boolean = true
) : Serializable {
    val durationMs: Long get() = endTimeMs - startTimeMs
}

// Built-in or User Saved Export Presets
@Entity(tableName = "presets")
data class ExportPreset(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val format: String = "MOV", // MOV or MP4
    val codec: String = "ProRes_ks", // ProRes_ks, H264, HEVC
    val proresProfile: String = "ProRes 422 HQ", // Profile description
    val resolution: String = "1080p", // 4K, 2K, 1080p, 720p, Custom
    val frameRate: String = "30", // 23.976, 24, 25, 29.97, 30, 50, 60
    val audioCodec: String = "PCM 24-bit / 48kHz",
    val colorSpace: String = "Rec. 709", // Rec. 709, Rec. 2020, P3-D65
    val hdrPassthrough: Boolean = false,
    val iconName: String = "movie"
) : Serializable {
    fun getEstimatedBitrateMbps(): Int {
        return when (codec) {
            "ProRes_ks" -> when (proresProfile) {
                "ProRes 4444 XQ" -> 500
                "ProRes 4444" -> 330
                "ProRes 422 HQ" -> 220
                "ProRes 422" -> 147
                "ProRes 422 LT" -> 102
                "ProRes 422 Proxy" -> 45
                else -> 147
            }
            "HEVC" -> 25
            else -> 15 // H.264 standard
        }
    }
}

// Batch Queue Job
@Entity(tableName = "export_jobs")
data class ExportJob(
    @PrimaryKey val id: String,
    val sourceName: String,
    val sourcePath: String,
    val sourceCodec: String,
    val sourceDurationMs: Long,
    val presetName: String,
    val outputFileName: String,
    val status: String, // "Waiting", "Encoding", "Done", "Error"
    val progress: Float, // 0.0 to 1.0
    val etaSeconds: Int,
    val startTimeMs: Long,
    val errorDetails: String? = null,
    val commandLog: String = "",
    val outputSizeEstimateBytes: Long = 0
) : Serializable
