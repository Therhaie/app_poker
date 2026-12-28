package com.example.poker_app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.io.File
import java.util.concurrent.TimeUnit

class CaptureActivity : AppCompatActivity() {
    private val video by lazy { intent.getBooleanExtra("video", false) }
    private val executor by lazy { ContextCompat.getMainExecutor(this) }
    private lateinit var preview: PreviewView
    private lateinit var shutter: MaterialButton
    private lateinit var status: TextView
    private var active: Recording? = null
    private var stopping = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) bindCamera() else fail("Camera permission is needed to capture. Gallery import is available.")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val body = column(12)
        body.label(if (video) "Record table" else "Photograph table", 22, white, true)
        status = body.label("Fill the frame with one table. Keep the phone steady.", 14, muted)
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
        body.add(preview, 1f, 0, 8)
        body.row {
            button("Cancel") { finish() }
            shutter = button(if (video) "Record • silent" else "Take photo", true, 8) {}
            shutter.isEnabled = false
        }
        install(body)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED) bindCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed || isFinishing) return@addListener
            runCatching {
                val provider = future.get()
                val camera = if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
                    CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val stream = Preview.Builder().build().apply { setSurfaceProvider(preview.surfaceProvider) }
                if (video) {
                    val recorder = Recorder.Builder().setQualitySelector(
                        QualitySelector.from(Quality.FHD, FallbackStrategy.higherQualityOrLowerThan(Quality.FHD))
                    ).build()
                    val capture = VideoCapture.withOutput(recorder)
                    provider.bindToLifecycle(this, camera, stream, capture)
                    shutter.setOnClickListener {
                        if (active == null) {
                            capture.targetRotation = preview.display.rotation
                            startVideo(recorder)
                        } else stopVideo()
                    }
                } else {
                    val photo = ImageCapture.Builder().build()
                    provider.bindToLifecycle(this, camera, stream, photo)
                    shutter.setOnClickListener {
                        shutter.isEnabled = false
                        photo.targetRotation = preview.display.rotation
                        val file = File.createTempFile("table", ".jpg", cacheDir)
                        photo.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(result: ImageCapture.OutputFileResults) = deliver(file)
                                override fun onError(error: ImageCaptureException) {
                                    file.delete()
                                    fail("Could not save this photo.")
                                }
                            })
                    }
                }
                shutter.isEnabled = true
            }.onFailure { fail("Camera unavailable. Try importing from the gallery.") }
        }, executor)
    }

    private fun startVideo(recorder: Recorder) {
        shutter.isEnabled = false
        runCatching {
            val file = File.createTempFile("table", ".mp4", cacheDir)
            val options = FileOutputOptions.Builder(file).build()
            active = recorder.prepareRecording(this, options).start(executor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> if (!stopping) {
                        shutter.text = "Stop"
                        shutter.isEnabled = true
                    }
                    is VideoRecordEvent.Status -> {
                        val seconds = TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos)
                        status.text = "Recording • %02d:%02d".format(seconds / 60, seconds % 60)
                    }
                    is VideoRecordEvent.Finalize -> {
                        active = null
                        if (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE &&
                            event.recordingStats.recordedDurationNanos > 0) deliver(file)
                        else {
                            file.delete()
                            fail("Recording failed. Check free space and try again.")
                        }
                    }
                }
            }
        }.onFailure { fail("Cannot start recording.") }
    }

    private fun stopVideo() {
        if (active == null || stopping) return
        stopping = true
        shutter.isEnabled = false
        status.text = "Saving video…"
        active?.stop()
    }

    override fun onStop() {
        stopVideo()
        super.onStop()
    }

    private fun deliver(file: File) {
        if (isDestroyed || isFinishing) {
            file.delete()
            return
        }
        setResult(RESULT_OK, Intent().putExtra("file", file.name).putExtra("video", video))
        finish()
    }

    private fun fail(message: String) {
        if (!isDestroyed && !isFinishing) {
            toast(message)
            finish()
        }
    }
}
