package com.visibly.phonecam.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.visibly.phonecam.CameraStreamService
import com.visibly.phonecam.R
import com.visibly.phonecam.security.PairingStore

class MainActivity : AppCompatActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) startStreamingService() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val pairingStore = PairingStore(this)
        val toggle = findViewById<Switch>(R.id.allowLaptopToggle)
        toggle.isChecked = pairingStore.getAllowLaptopAccess()
        toggle.setOnCheckedChangeListener { _, isChecked ->
            pairingStore.setAllowLaptopAccess(isChecked)
        }

        findViewById<TextView>(R.id.pairingCodeLabel).text =
            "Pairing code (type into desktop app): ${pairingStore.getOrCreatePairingCode()}"

        ensureCameraPermissionThenStart()
    }

    private fun ensureCameraPermissionThenStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startStreamingService()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startStreamingService() {
        val intent = Intent(this, CameraStreamService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
}
