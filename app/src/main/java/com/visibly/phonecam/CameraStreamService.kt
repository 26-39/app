package com.visibly.phonecam

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.visibly.phonecam.security.PairingStore
import com.visibly.phonecam.signaling.NsdHelper
import com.visibly.phonecam.signaling.SignalingServer
import com.visibly.phonecam.webrtc.WebRtcClient
import org.json.JSONObject
import org.webrtc.IceCandidate
import org.webrtc.SessionDescription

/**
 * Keeps the camera session + PeerConnection + signaling server alive independent of the
 * activity's lifecycle, with a persistent, non-dismissible-while-streaming notification. This
 * notification is the "camera in use" guarantee required even on devices/launchers that let you
 * hide other notifications.
 */
class CameraStreamService : Service() {

    companion object {
        const val CHANNEL_ID = "phonecam_streaming"
        const val NOTIFICATION_ID = 42
        const val SIGNALING_PORT = 8787
    }

    private var signalingServer: SignalingServer? = null
    private var nsdHelper: NsdHelper? = null
    private var webRtcClient: WebRtcClient? = null

    /** The master "Allow laptop access" toggle — when false, every offer needs an explicit
     *  Allow/Deny from the user before streaming starts, regardless of pairing status. */
    private var allowLaptopAccess = false
    private var pendingConnectSession: SignalingServer.Session? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        allowLaptopAccess = PairingStore(this).getAllowLaptopAccess()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NOTIFICATION_ID,
            buildNotification("Ready — waiting for desktop connection"),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0,
        )

        webRtcClient = WebRtcClient(
            context = this,
            onLocalIceCandidate = { candidate ->
                signalingServer?.broadcast(JSONObject().apply {
                    put("type", "ice")
                    put("candidate", WebRtcClient.iceCandidateToJson(candidate))
                })
            },
        )

        signalingServer = SignalingServer(
            port = SIGNALING_PORT,
            pairingCode = PairingStore(this).getOrCreatePairingCode(),
            onOffer = { offerJson, session -> handleIncomingOffer(offerJson, session) },
            onIceCandidate = { candidateJson ->
                webRtcClient?.addRemoteIceCandidate(WebRtcClient.iceCandidateFromJson(candidateJson))
            },
            onSwitchCamera = { /* Phase 1.5: route to CameraX front/rear switch */ },
        ).also { it.start() }

        nsdHelper = NsdHelper(this, SIGNALING_PORT).also { it.advertise() }

        return START_STICKY
    }

    private fun handleIncomingOffer(offerJson: JSONObject, session: SignalingServer.Session) {
        if (!allowLaptopAccess) {
            // Hold the session and surface an Allow/Deny prompt via the activity/notification
            // action; do NOT touch the camera or create an answer until the user responds.
            pendingConnectSession = session
            updateNotification("Desktop wants to connect — open app to Allow/Deny")
            return
        }
        beginStreamingFor(offerJson, session)
    }

    /** Called once the user taps Allow (or immediately if the toggle is already on). The
     *  desktop sent an OFFER (it's recvonly), so the phone sets it as the remote description
     *  and creates the ANSWER — see webrtc-receiver.js on the desktop side for the matching
     *  half of this exchange.
     *
     *  NOTE: webRtcClient.start(cameraCapturer) must already have been called (from
     *  MainActivity, once CameraX's CameraProvider resolves a capturer for the current lens
     *  facing) before this fires, since the PeerConnection and track need to exist first. */
    fun beginStreamingFor(offerJson: JSONObject, session: SignalingServer.Session) {
        updateNotification("Streaming to connected desktop")
        val remoteOffer = SessionDescription(
            SessionDescription.Type.OFFER,
            offerJson.getString("sdp"),
        )
        webRtcClient?.setRemoteOfferAndCreateAnswer(remoteOffer) { answer ->
            session.sendJson(JSONObject().apply {
                put("type", "answer")
                put("sdp", answer.description)
            })
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Visibly PhoneCam is streaming")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true) // not user-dismissible while the service is alive
            .build()

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Camera streaming", NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        webRtcClient?.stop()
        signalingServer?.stop()
        nsdHelper?.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
