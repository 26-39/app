package com.visibly.phonecam.signaling

import android.util.Log
import fi.iki.elonen.NanoWSD
import org.json.JSONObject
import java.io.IOException

/**
 * Phase 1: a single desktop connects at a time, no auth yet beyond a shared pairing code typed
 * once on first connect (replaced by Ed25519 challenge-response in Phase 3 — see
 * docs/PAIRING_AND_SECURITY.md). Runs on 0.0.0.0 but is only ever reachable on the LAN since
 * there's no port forwarding and no cloud relay anywhere in this app.
 */
class SignalingServer(
    port: Int,
    private val pairingCode: String,
    private val onOffer: (JSONObject, Session) -> Unit,
    private val onIceCandidate: (JSONObject) -> Unit,
    private val onSwitchCamera: () -> Unit,
) : NanoWSD(port) {

    interface Session {
        fun sendJson(obj: JSONObject)
    }

    private var activeSocket: WebSocket? = null

    override fun openWebSocket(handshake: IHTTPSession): WebSocket {
        val socket = PhoneCamSocket(handshake)
        return socket
    }

    inner class PhoneCamSocket(handshake: IHTTPSession) : WebSocket(handshake), Session {
        private var authenticated = false

        override fun sendJson(obj: JSONObject) {
            try {
                send(obj.toString())
            } catch (e: IOException) {
                Log.e("SignalingServer", "send failed", e)
            }
        }

        override fun onOpen() {
            activeSocket = this
        }

        override fun onMessage(message: WebSocketFrame) {
            val json = JSONObject(message.textPayload ?: return)
            when (json.optString("type")) {
                "auth" -> {
                    authenticated = json.optString("pairingCode") == pairingCode
                    sendJson(JSONObject().put("type", "auth_result").put("ok", authenticated))
                }
                "offer" -> if (authenticated) onOffer(json, this)
                "ice" -> if (authenticated) onIceCandidate(json.getJSONObject("candidate"))
                "switch_camera" -> if (authenticated) onSwitchCamera()
            }
        }

        override fun onClose(code: WebSocketFrame.CloseCode?, reason: String?, initiatedByRemote: Boolean) {
            if (activeSocket == this) activeSocket = null
        }

        override fun onException(exception: IOException?) {
            Log.e("SignalingServer", "socket error", exception)
        }

        override fun onPong(pong: WebSocketFrame?) {}
    }

    fun broadcast(obj: JSONObject) {
        activeSocket?.let { (it as PhoneCamSocket).sendJson(obj) }
    }
}
