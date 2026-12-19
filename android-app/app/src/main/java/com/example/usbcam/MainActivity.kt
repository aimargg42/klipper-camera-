package com.example.usbcam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.usbcam.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var streaming = false

    private val requestPermissionLauncher =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startStreaming()
            } else {
                binding.statusText.text = "Se necesita permiso de camara para continuar."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        updateUi()

        binding.toggleButton.setOnClickListener {
            if (streaming) {
                stopStreaming()
            } else {
                requestCameraAndStart()
            }
        }
    }

    private fun requestCameraAndStart() {
        val hasPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            startStreaming()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startStreaming() {
        val intent = Intent(this, CameraStreamService::class.java)
        ContextCompat.startForegroundService(this, intent)
        streaming = true
        updateUi()
    }

    private fun stopStreaming() {
        val intent = Intent(this, CameraStreamService::class.java).apply {
            action = CameraStreamService.ACTION_STOP
        }
        startService(intent)
        streaming = false
        updateUi()
    }

    private fun updateUi() {
        binding.toggleButton.text = if (streaming) "Detener camara" else "Iniciar camara"
        binding.statusText.text = if (streaming) {
            "Transmitiendo en 127.0.0.1:8080\n" +
                "Conecta el movil por USB y usa 'adb forward tcp:8080 tcp:8080' " +
                "en el host de Klipper (ver host-scripts)."
        } else {
            "Pulsa 'Iniciar camara' para empezar a transmitir.\n" +
                "No requiere WiFi: todo viaja por el cable USB."
        }
    }
}
