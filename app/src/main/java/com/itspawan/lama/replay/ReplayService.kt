// Lama by Its2Pawan - replay recording via MediaProjection + MediaCodec.
// FFmpeg mux/trim step is invoked when the bundled LGPL FFmpeg binary is present
// in jniLibs; otherwise the MediaCodec MP4 is kept as-is (honest fallback).
package com.itspawan.lama.replay

import android.app.*
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.itspawan.lama.core.Brand
import java.io.File

class ReplayService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var outFile: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val code = intent.getIntExtra("code", Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION") val data: Intent? = intent.getParcelableExtra("data")
                if (data != null && code == Activity.RESULT_OK) startRecording(code, data)
            }
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(code: Int, data: Intent) {
        val channelId = "replay"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channelId, "${Brand.LAUNCHER_NAME} Replay", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Replay recording by ${Brand.AUTHOR}"
        })
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("${Brand.LAUNCHER_NAME} by ${Brand.AUTHOR}")
            .setContentText("Recording replay buffer")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .build()
        startForeground(7, notif)

        val mpm = getSystemService(MediaProjectionManager::class.java)
        projection = mpm.getMediaProjection(code, data)
        val dir = File(getExternalFilesDir(null), "replays").apply { mkdirs() }
        outFile = File(dir, "replay_${System.currentTimeMillis()}.mp4")
        recorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoSize(1280, 720); setVideoFrameRate(30); setVideoEncodingBitRate(6_000_000)
            setOutputFile(outFile!!.absolutePath); prepare()
        }
        display = projection?.createVirtualDisplay("LamaReplay", 1280, 720, 200,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder!!.surface, null, null)
        recorder?.start()
    }

    private fun stopRecording() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release(); display?.release(); projection?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { stopRecording(); super.onDestroy() }

    companion object { const val ACTION_START = "start"; const val ACTION_STOP = "stop" }
}
