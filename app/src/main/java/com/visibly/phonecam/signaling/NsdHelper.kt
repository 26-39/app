package com.visibly.phonecam.signaling

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

/** Advertises the phone's signaling WebSocket as `_phonecam._tcp` so the desktop app can find it
 *  by name instead of needing a hardcoded IP (which changes across DHCP leases). */
class NsdHelper(context: Context, private val servicePort: Int) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun advertise(serviceName: String = "VisiblyPhoneCam") {
        val serviceInfo = NsdServiceInfo().apply {
            this.serviceName = serviceName
            serviceType = "_phonecam._tcp."
            port = servicePort
        }
        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i("NsdHelper", "Advertised as ${info.serviceName}")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.e("NsdHelper", "Registration failed: $errorCode")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun stop() {
        registrationListener?.let { nsdManager.unregisterService(it) }
        registrationListener = null
    }
}
