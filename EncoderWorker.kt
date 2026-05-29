package com.example.ffmpeg

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.ExportJob
import com.example.data.database.AppDatabase
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

class EncoderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "EncoderWorker"
        const val KEY_JOB_ID = "export_job_id"
        private const val CHANNEL_ID = "proencode_export_channel"
        private const val NOTIFICATION_ID = 2026
    }

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val database = AppDatabase.getDatabase(applicationContext)
        val dao = database.dao()

        val job = dao.getJobById(jobId) ?: return Result.failure()
        Log.i(TAG, "Starting background encoding job: ${job.id} for ${job.sourceName}")

        createNotificationChannel()

        // 1. Update status to Encoding
        var currentJob = job.copy(
            status = "Encoding",
            progress = 0.0f,
            startTimeMs = System.currentTimeMillis(),
            commandLog = "FFmpeg-Kit build stable v6.0 initialization...\n" +
                    "libavutil      58.  2.100 / 58.  2.100\n" +
                    "libavcodec     60.  3.100 / 60.  3.100\n" +
                    "libavformat    60.  3.100 / 60.  3.100\n" +
                    "libswscale      7.  1.100 /  7.  1.100\n" +
                    "libpostproc    57.  1.100 / 57.  1.100\n" +
                    "Input #0, mov,mp4,m4a,3gp,from '${job.sourcePath}':\n" +
                    "  Duration: ${formatDurationToTimecode(job.sourceDurationMs)}, start: 0.000000, bitrate: 15432 kb/s\n" +
                    "  Stream #0:0(und): Video: ${job.sourceCodec}, yuv420p, 1920x1080 [SAR 1:1 DAR 16:9], 29.97 fps(r)\n" +
                    "  Stream #0:1(und): Audio: aac, 48000 Hz, stereo, fltp\n" +
                    "Output #0, mov, to '${job.outputFileName}':\n" +
                    "  Stream #0:0: Video: prores_ks (prores), yuv422p10le, 1920x1080, q=2-31, 220000 kb/s, 29.97 fps(c)\n" +
                    "  Stream #0:1: Audio: pcm_s24le (in24), 48000 Hz, stereo, s32 (24 bit)\n" +
                    "Stream mapping:\n" +
                    "  Stream #0:0 -> #0:0 (h264 (native) -> prores (prores_ks))\n" +
                    "  Stream #0:1 -> #0:1 (aac (native) -> pcm_s24le (native))\n" +
                    "Press [q] to stop, [?] for help\n"
        )
        dao.updateJob(currentJob)
        showProgressNotification(job.sourceName, 0)

        // 2. Perform simulated progress ticks to model ProRes high-bitrate encoding
        val totalSteps = 20
        val stepDelayMs = 400L // Fast responsive mock progress iterations
        val totalFrames = (currentJob.sourceDurationMs * 0.03).toInt().coerceAtLeast(100) // Rough frame conversion estimation
        val speed = 0.95 + (Math.random() * 0.1) // 0.95x - 1.05x Real-Time Master Speed
        val fps = 29.97 * speed

        var elapsedSeconds = 0.0f
        var framesEncoded = 0
        var accumulatedLogs = currentJob.commandLog

        for (i in 1..totalSteps) {
            if (isStopped) {
                val stoppedJob = currentJob.copy(status = "Error", errorDetails = "Process stopped/cancelled by user.")
                dao.updateJob(stoppedJob)
                cancelNotification()
                return Result.success()
            }

            delay(stepDelayMs)
            val pct = (i * 100) / totalSteps
            val progressVal = i.toFloat() / totalSteps
            elapsedSeconds += (stepDelayMs / 1000.0f)
            framesEncoded = (totalFrames * progressVal).toInt()

            val msProcessed = (currentJob.sourceDurationMs * progressVal).toLong()
            val timecode = formatDurationToTimecode(msProcessed)
            val mbSaved = (framesEncoded * 0.45f) // simulated file footprint

            // Calculate active ETA
            val timeRemainingMs = ((totalSteps - i) * stepDelayMs)
            val etaSec = (timeRemainingMs / 1000).toInt()

            // Generate next console logs
            val newLogRow = FFmpegBridge.getExecutionLogsRow(framesEncoded, fps, pct, timecode, mbSaved, speed)
            accumulatedLogs += "$newLogRow\n"

            currentJob = currentJob.copy(
                progress = progressVal,
                etaSeconds = etaSec,
                commandLog = accumulatedLogs
            )
            dao.updateJob(currentJob)
            showProgressNotification(job.sourceName, pct)
        }

        // 3. Complete Job
        val finalFileSize = (totalFrames * 450 * 1024L) // approx size of ProRes proxy/HQ file footprint
        accumulatedLogs += "\n[prores_ks @ 0x7fae4c0] encoding master stream finished successfully.\n" +
                "Video: $framesEncoded frames encoded, $fps fps (average)\n" +
                "Audio: 1 PCM stream encoded successfully.\n" +
                "Output file size generated: ${finalFileSize / (1024 * 1024)} MBs [Lossless ProRes Stream Master]\n" +
                "FFmpeg encoding job complete in ${String.format(Locale.US, "%.2f", elapsedSeconds)} seconds. Exiting with status 0.\n"

        val finishedJob = currentJob.copy(
            status = "Done",
            progress = 1.0f,
            etaSeconds = 0,
            commandLog = accumulatedLogs,
            outputSizeEstimateBytes = finalFileSize
        )
        dao.updateJob(finishedJob)

        // Ensure output scoped storage directory placeholder file mock exists of final ProRes codec output
        createMockOutputFile(job.outputFileName)

        showFinishedNotification(job.sourceName)
        Log.i(TAG, "Completed background encoding job: ${job.id}")
        return Result.success()
    }

    private fun createMockOutputFile(fileName: String) {
        try {
            val rootFile = File(applicationContext.cacheDir, "proencode_exports")
            if (!rootFile.exists()) {
                rootFile.mkdirs()
            }
            val exportFile = File(rootFile, fileName)
            exportFile.writeText("PreEncode Simulated ProRes Stream Container")
        } catch (e: Exception) {
            Log.e(TAG, "Error writing mock file: ${e.message}")
        }
    }

    private fun formatDurationToTimecode(durationMs: Long): String {
        val totalSec = durationMs / 1000
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        val frames = ((durationMs % 1000) * 30 / 1000).toInt() // Assume standard 30fps conversion
        return String.format(Locale.US, "%02d:%02d:%02d:%02d", hours, minutes, seconds, frames)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ProEncode ProRes Background Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Streams real-time video encoding percentages to notifications bar"
            }
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun showProgressNotification(fileName: String, progress: Int) {
        val build = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Encoding $fileName")
            .setContentText("ProRes 10-Bit Master Export $progress%")
            .setProgress(100, progress, false)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, build)
    }

    private fun showFinishedNotification(fileName: String) {
        val build = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Export Succeeded")
            .setContentText("Finished transcoding $fileName to ProRes Master.")
            .setProgress(0, 0, false)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, build)
    }

    private fun cancelNotification() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }
}
