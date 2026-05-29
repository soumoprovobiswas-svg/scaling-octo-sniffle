package com.example.ffmpeg

import com.example.data.ExportPreset
import java.util.Locale

object FFmpegBridge {

    /**
     * Translates a ProRes profile label into the corresponding -profile:v flag value.
     * Profile mappings:
     * 0 = ProRes Proxy
     * 1 = ProRes LT
     * 2 = ProRes Standard (422)
     * 3 = ProRes HQ
     * 4 = ProRes 4444
     * 5 = ProRes 4444 XQ
     */
    fun mapProfileToVal(profile: String): Int {
        return when (profile) {
            "ProRes 4444 XQ" -> 5
            "ProRes 4444" -> 4
            "ProRes 422 HQ" -> 3
            "ProRes 422" -> 2
            "ProRes 422 LT" -> 1
            "ProRes 422 Proxy" -> 0
            else -> 3 // Default HQ
        }
    }

    /**
     * Translates a resolution string into width:height mapping for FFmpeg.
     */
    fun mapResolutionToScale(resolution: String): String {
        return when {
            resolution.contains("4K") -> "3840:2160"
            resolution.contains("2K") -> "2048:1080"
            resolution.contains("1080p") -> "1920:1080"
            resolution.contains("720p") -> "1280:720"
            else -> "scale=scale_width:scale_height"
        }
    }

    /**
     * Formats raw command arguments based on preset, video, and audio configs.
     */
    fun generateCommand(
        inputPath: String,
        outputPath: String,
        preset: ExportPreset,
        startMs: Long,
        endMs: Long
    ): String {
        val sb = StringBuilder("ffmpeg -y")

        // In/Out Trimming parameters
        if (startMs > 0) {
            val startSec = startMs / 1000.0
            sb.append(String.format(Locale.US, " -ss %.3f", startSec))
        }
        if (endMs > 0 && endMs > startMs) {
            val durationSec = (endMs - startMs) / 1000.0
            sb.append(String.format(Locale.US, " -t %.3f", durationSec))
        }

        // Input
        sb.append(" -i \"$inputPath\"")

        // Video codec & specs
        if (preset.codec == "ProRes_ks") {
            sb.append(" -vcodec prores_ks")
            val pVal = mapProfileToVal(preset.proresProfile)
            sb.append(" -profile:v $pVal")
            if (preset.proresProfile.contains("4444")) {
                sb.append(" -pix_fmt yuva444p10le") // Supports Alpha channel metadata
            } else {
                sb.append(" -pix_fmt yuv422p10le") // Standard 10-bit mastering
            }
        } else if (preset.codec == "HEVC") {
            sb.append(" -vcodec libx265 -tag:v hvc1")
        } else {
            sb.append(" -vcodec libx264")
        }

        // Scale resolution
        if (preset.resolution != "Custom" && !preset.resolution.contains("Original")) {
            val scale = mapResolutionToScale(preset.resolution)
            sb.append(" -vf scale=$scale")
        }

        // Frame rate
        if (preset.frameRate != "Original") {
            sb.append(" -r ${preset.frameRate}")
        }

        // Color Space metadata injection
        when (preset.colorSpace) {
            "Rec. 2020" -> {
                sb.append(" -color_primaries bt2020 -color_trc arib-std-b67 -colorspace bt2020nc")
                if (preset.hdrPassthrough) {
                    sb.append(" -metadata:s:v:0 master-display=\"G(13250,34500)B(7500,3000)R(34000,16000)WP(15635,16450)L(10000000,1)\" -metadata:s:v:0 max-cll=\"1000,400\"")
                }
            }
            "P3-D65" -> {
                sb.append(" -color_primaries smpte432 -color_trc iec61966-2-1 -colorspace bt709")
            }
            else -> { // Rec. 709 (Default Standard Broadcast SDR)
                sb.append(" -color_primaries bt709 -color_trc bt709 -colorspace bt709")
            }
        }

        // Audio specifications
        if (preset.audioCodec.contains("PCM")) {
            sb.append(" -acodec pcm_s24le -ar 48000")
        } else if (preset.audioCodec.contains("AAC")) {
            val kbps = if (preset.audioCodec.contains("320")) "320k" else "192k"
            sb.append(" -acodec aac -b:a $kbps -ar 48000")
        } else {
            sb.append(" -an") // Audio disabled fallback
        }

        // End output file
        sb.append(" \"$outputPath\"")

        return sb.toString()
    }

    /**
     * Helper to generate live simulated ffmpeg console logging rows
     */
    fun getExecutionLogsRow(frame: Int, fps: Double, pct: Int, timecode: String, mbSaved: Float, speed: Double): String {
        return String.format(
            Locale.US,
            "frame=%5d fps=%4.1f q=-0.0 size=%8.1fkB time=%s bitrate=144212.4kbits/s speed=%4.2fx [Encode Progress: %d%% completed]",
            frame, fps, mbSaved * 1024.0, timecode, speed, pct
        )
    }
}
