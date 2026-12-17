package com.lockin.blocking

import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.lockin.data.FocusRepository
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class DomainVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var terminalError: String? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            terminalError = null
            stopFiltering()
            return START_NOT_STICKY
        }
        if (running.compareAndSet(false, true)) startFiltering()
        return START_STICKY
    }

    private fun startFiltering() {
        terminalError = null
        try {
            val descriptor = Builder()
                .setSession("LOCK IN domain filter")
                .setMtu(1500)
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(DNS_ADDRESS)
                .addRoute(DNS_ADDRESS, 32)
                .establish() ?: throw IllegalStateException("Android did not establish the VPN interface.")
            tunnel = descriptor
            startForeground(NOTIFICATION_ID, buildNotification())
            getSharedPreferences("lock_in", MODE_PRIVATE).edit()
                .putBoolean(FocusRepository.KEY_VPN_RUNNING, true)
                .remove(KEY_VPN_ERROR)
                .apply()
            worker = thread(name = "lock-in-dns-vpn") { processDns(descriptor) }
        } catch (error: Exception) {
            running.set(false)
            terminalError = error.message ?: "Android could not establish the VPN."
            getSharedPreferences("lock_in", MODE_PRIVATE).edit()
                .putBoolean(FocusRepository.KEY_VPN_RUNNING, false)
                .putString(KEY_VPN_ERROR, terminalError)
                .apply()
            stopSelf()
        }
    }

    private fun processDns(descriptor: ParcelFileDescriptor) {
        val input = FileInputStream(descriptor.fileDescriptor)
        val output = FileOutputStream(descriptor.fileDescriptor)
        val packet = ByteArray(32 * 1024)
        while (running.get()) {
            try {
                val length = input.read(packet)
                if (length <= 0) continue
                val parsed = DnsPacket.parse(packet, length) ?: continue
                val domain = parsed.domain
                val response = if (BlockingRules.domainMatches(
                        domain,
                        FocusRepository(this).settings().blockedDomains
                    )
                ) {
                    DnsPacket.response(packet, length, parsed, parsed.query.copyOf().apply {
                        this[2] = ((this[2].toInt() and 0x01) or 0x80 or 0x03).toByte()
                        this[3] = (this[3].toInt() and 0xF0).toByte()
                        this[6] = 0
                        this[7] = 0
                        this[8] = 0
                        this[9] = 0
                        this[10] = 0
                        this[11] = 0
                    })
                } else {
                    val forwarded = forwardDns(parsed.query)
                    if (forwarded != null) DnsPacket.response(packet, length, parsed, forwarded)
                    else DnsPacket.response(packet, length, parsed, DnsPacket.errorResponse(parsed.query))
                }
                if (response != null) output.write(response)
            } catch (error: Exception) {
                if (!running.get()) break
                val errorMessage = "The DNS tunnel stopped unexpectedly."
                terminalError = errorMessage
                Log.e(TAG, errorMessage, error)
                getSharedPreferences("lock_in", MODE_PRIVATE).edit()
                    .putBoolean(FocusRepository.KEY_VPN_RUNNING, false)
                    .putString(KEY_VPN_ERROR, errorMessage)
                    .apply()
                running.set(false)
                stopSelf()
                break
            }
        }
    }

    private fun forwardDns(query: ByteArray): ByteArray? {
        for (address in configuredDnsServers()) {
            try {
                DatagramSocket().use { socket ->
                    if (!protect(socket)) return null
                    socket.soTimeout = DNS_TIMEOUT_MS
                    socket.connect(address, DNS_PORT)
                    socket.send(DatagramPacket(query, query.size))
                    val buffer = ByteArray(4096)
                    val reply = DatagramPacket(buffer, buffer.size)
                    socket.receive(reply)
                    if (reply.length >= 12 &&
                        buffer[0] == query[0] && buffer[1] == query[1] &&
                        (buffer[2].toInt() and 0x80) != 0
                    ) return buffer.copyOf(reply.length)
                }
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun configuredDnsServers(): List<java.net.InetAddress> {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val preferred = connectivity.activeNetwork
        return connectivity.allNetworks
            .filter { network ->
                val capabilities = connectivity.getNetworkCapabilities(network)
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN).not()
            }
            .sortedByDescending { it == preferred }
            .flatMap { network -> connectivity.getLinkProperties(network)?.dnsServers.orEmpty() }
            .distinct()
    }

    private fun stopFiltering() {
        running.set(false)
        runCatching { tunnel?.close() }
        tunnel = null
        worker?.interrupt()
        worker = null
        val preferences = getSharedPreferences("lock_in", MODE_PRIVATE).edit()
            .putBoolean(FocusRepository.KEY_VPN_RUNNING, false)
        if (terminalError == null) preferences.remove(KEY_VPN_ERROR)
        preferences.apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Website filtering", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("LOCK IN website filter")
            .setContentText("DNS filtering is active. Allowed lookups use your network DNS.")
            .setOngoing(true)
        pendingIntent?.let(builder::setContentIntent)
        return builder
            .build()
    }

    override fun onRevoke() {
        terminalError = null
        stopFiltering()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopFiltering()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.lockin.action.STOP_VPN"
        private const val VPN_ADDRESS = "10.77.0.1"
        private const val DNS_ADDRESS = "10.77.0.2"
        private const val DNS_PORT = 53
        private const val DNS_TIMEOUT_MS = 2_000
        private const val CHANNEL_ID = "lock_in_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "LockInVpn"
        const val KEY_VPN_ERROR = "vpn_error"
    }
}

private data class ParsedDns(val domain: String, val query: ByteArray, val ipHeaderLength: Int, val udpOffset: Int)

private object DnsPacket {
    fun parse(packet: ByteArray, length: Int): ParsedDns? {
        if (length < 28 || packet[0].toInt().ushr(4) != 4 || (packet[9].toInt() and 0xff) != 17) return null
        val ipHeaderLength = (packet[0].toInt() and 0x0f) * 4
        val udpOffset = ipHeaderLength
        if (length < udpOffset + 20) return null
        val destinationPort = u16(packet, udpOffset + 2)
        val dnsOffset = udpOffset + 8
        val dnsLength = u16(packet, udpOffset + 4) - 8
        if (destinationPort != DNS_PORT || dnsLength < 17 || dnsOffset + dnsLength > length) return null
        val query = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)
        if ((query[2].toInt() and 0x80) != 0 || u16(query, 4) != 1) return null
        var offset = 12
        val labels = mutableListOf<String>()
        while (offset < query.size) {
            val labelLength = query[offset++].toInt() and 0xff
            if (labelLength == 0) break
            if (labelLength > 63 || offset + labelLength > query.size) return null
            labels += query.copyOfRange(offset, offset + labelLength).toString(Charsets.US_ASCII)
            offset += labelLength
        }
        if (labels.isEmpty()) return null
        return ParsedDns(labels.joinToString(".").lowercase(), query, ipHeaderLength, udpOffset)
    }

    fun response(original: ByteArray, originalLength: Int, parsed: ParsedDns, dnsResponse: ByteArray): ByteArray {
        val result = ByteArray(parsed.udpOffset + 8 + dnsResponse.size)
        original.copyInto(result, endIndex = parsed.ipHeaderLength)
        result[12] = original[16]
        result[13] = original[17]
        result[14] = original[18]
        result[15] = original[19]
        result[16] = original[12]
        result[17] = original[13]
        result[18] = original[14]
        result[19] = original[15]
        val sourcePort = u16(original, parsed.udpOffset)
        val destinationPort = u16(original, parsed.udpOffset + 2)
        put16(result, parsed.udpOffset, destinationPort)
        put16(result, parsed.udpOffset + 2, sourcePort)
        put16(result, parsed.udpOffset + 4, 8 + dnsResponse.size)
        put16(result, parsed.udpOffset + 6, 0)
        dnsResponse.copyInto(result, parsed.udpOffset + 8)
        put16(result, 2, result.size)
        put16(result, 10, 0)
        put16(result, 10, checksum(result, 0, parsed.ipHeaderLength))
        return result
    }

    fun errorResponse(query: ByteArray): ByteArray = query.copyOf().apply {
        this[2] = ((this[2].toInt() and 0x01) or 0x80 or 0x02).toByte()
        this[3] = (this[3].toInt() and 0xF0).toByte()
        this[6] = 0
        this[7] = 0
        this[8] = 0
        this[9] = 0
        this[10] = 0
        this[11] = 0
    }

    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var index = offset
        while (index + 1 < offset + length) {
            sum += u16(data, index)
            index += 2
        }
        if (index < offset + length) sum += (data[index].toInt() and 0xff) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun u16(data: ByteArray, offset: Int) =
        ((data[offset].toInt() and 0xff) shl 8) or (data[offset + 1].toInt() and 0xff)

    private fun put16(data: ByteArray, offset: Int, value: Int) {
        data[offset] = (value ushr 8).toByte()
        data[offset + 1] = value.toByte()
    }

    private const val DNS_PORT = 53
}
