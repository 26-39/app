package com.visibly.phonecam.webrtc

import android.content.Context
import android.util.Log
import org.json.JSONObject
import org.webrtc.*

/**
 * Phase 1 scope: one outgoing video track, no data channel yet (front/rear switching via data
 * channel is a Phase 1.5 addition once the basic path is validated), host candidates only.
 *
 * NOTE: this file targets the `stream-webrtc-android` artifact's API surface (a maintained fork
 * of the org.webrtc bindings). It has not been compiled against a real SDK in this environment —
 * treat method names as "this is the shape of the call", and check them against whatever WebRTC
 * Android artifact version you lock in, since these APIs shift between releases.
 */
class WebRtcClient(
    private val context: Context,
    private val onLocalIceCandidate: (IceCandidate) -> Unit,
    private val onLog: (String) -> Unit = {},
) {
    private val eglBase: EglBase = EglBase.create()

    private val peerConnectionFactory: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    private var peerConnection: PeerConnection? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    /** Local-network-only: zero ICE servers, host candidates gather automatically. */
    private val rtcConfig = PeerConnection.RTCConfiguration(emptyList()).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        iceTransportsType = PeerConnection.IceTransportsType.ALL // host only, since no servers configured
    }

    fun start(cameraCapturer: CameraVideoCapturer) {
        videoSource = peerConnectionFactory.createVideoSource(cameraCapturer.isScreencast)
        surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
        cameraCapturer.initialize(surfaceTextureHelper, context, videoSource!!.capturerObserver)
        cameraCapturer.startCapture(1280, 720, 30)

        videoTrack = peerConnectionFactory.createVideoTrack("phonecam_v0", videoSource)

        peerConnection = peerConnectionFactory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) = onLocalIceCandidate(candidate)
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    onLog("ICE state: $state")
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(channel: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
            }
        )
        peerConnection?.addTrack(videoTrack)
    }

    /** Phone is always the answerer in Phase 1: the desktop (recvonly) sends the offer, the
     *  phone sets it as remote, creates an answer, sets that as local, and hands it back via
     *  [onAnswerReady]. */
    fun setRemoteOfferAndCreateAnswer(offer: SessionDescription, onAnswerReady: (SessionDescription) -> Unit) {
        peerConnection?.setRemoteDescription(object : SdpObserverAdapter() {
            override fun onSetSuccess() {
                peerConnection?.createAnswer(object : SdpObserverAdapter() {
                    override fun onCreateSuccess(desc: SessionDescription) {
                        peerConnection?.setLocalDescription(SdpObserverAdapter(), desc)
                        onAnswerReady(desc)
                    }
                }, MediaConstraints())
            }
        }, offer)
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        peerConnection?.addIceCandidate(candidate)
    }

    fun stop() {
        videoTrack?.dispose()
        videoSource?.dispose()
        surfaceTextureHelper?.dispose()
        peerConnection?.close()
        peerConnection?.dispose()
    }

    companion object {
        fun iceCandidateToJson(c: IceCandidate) = JSONObject().apply {
            put("sdpMid", c.sdpMid)
            put("sdpMLineIndex", c.sdpMLineIndex)
            put("candidate", c.sdp)
        }

        fun iceCandidateFromJson(o: JSONObject) = IceCandidate(
            o.getString("sdpMid"),
            o.getInt("sdpMLineIndex"),
            o.getString("candidate"),
        )
    }
}

/** Small adapter so call sites only override what they need. */
open class SdpObserverAdapter : SdpObserver {
    open override fun onCreateSuccess(desc: SessionDescription?) {}
    open override fun onSetSuccess() {}
    override fun onCreateFailure(error: String?) { Log.e("WebRtcClient", "createFailure: $error") }
    override fun onSetFailure(error: String?) { Log.e("WebRtcClient", "setFailure: $error") }
}
