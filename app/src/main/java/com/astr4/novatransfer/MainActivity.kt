package com.astr4.novatransfer

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.DecimalFormat
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var manager: WifiP2pManager
    private lateinit var channel: WifiP2pManager.Channel
    private lateinit var receiver: BroadcastReceiver
    private var receiverRegistered = false
    private val peers = mutableListOf<WifiP2pDevice>()
    private val io = Executors.newCachedThreadPool()
    private var chosenFile: Uri? = null
    private var chosenName = ""
    private var chosenSize = 0L
    private var connectedAddress: String? = null
    private var isGroupOwner = false
    private var server: ServerSocket? = null
    private lateinit var status: TextView
    private lateinit var peerList: LinearLayout
    private lateinit var fileInfo: TextView
    private lateinit var progress: ProgressBar
    private lateinit var history: TextView
    private val historyLines = mutableListOf<String>()


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        manager = getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        channel = manager.initialize(this, mainLooper, null)
        setupReceiver()
        requestNeededPermissions()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF080B12.toInt()) }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(24)) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = TextView(this).apply { text = "NOVA\nTRANSFER"; textSize = 23f; setTextColor(0xFFFFFFFF.toInt()); setTypeface(null, 1) }
        val version = TextView(this).apply { text = "  •  LOCAL SHARE"; textSize = 10f; setTextColor(0xFF35A7FF.toInt()) }
        top.addView(brand); top.addView(version); body.addView(top)
        body.addView(space(16))
        val hero = panel().apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(18), dp(18), dp(18)) }
        hero.addView(label("TRANSFER WITHOUT LIMITS", 11f, 0xFF35A7FF.toInt(), true))
        hero.addView(label("Move files at\nlocal-network speed.", 25f, 0xFFFFFFFF.toInt(), true))
        hero.addView(label("No mobile data required. Connect nearby Android devices using Wi-Fi Direct.", 13f, 0xFF9AA7BA.toInt(), false))
        body.addView(hero)
        body.addView(space(18))
        body.addView(sectionTitle("SEND FILES"))
        val select = actionButton("＋   Choose file to send") { openPicker() }
        body.addView(select)
        fileInfo = label("No file selected", 12f, 0xFF9AA7BA.toInt(), false)
        body.addView(fileInfo)
        body.addView(space(14))
        body.addView(sectionTitle("NEARBY DEVICES"))
        status = label("Ready to discover nearby devices", 13f, 0xFF9AA7BA.toInt(), false)
        body.addView(status)
        body.addView(space(8))
        body.addView(actionButton("⌕   Find nearby devices") { discoverPeers() })
        peerList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(peerList)
        body.addView(space(14))
        body.addView(sectionTitle("TRANSFER STATUS"))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 0; progressTintList = android.content.res.ColorStateList.valueOf(0xFF35A7FF.toInt()) }
        body.addView(progress, LinearLayout.LayoutParams(-1, dp(7)))
        body.addView(space(6))
        body.addView(label("Keep NOVA TRANSFER open on both devices while transferring.", 11f, 0xFF8290A5.toInt(), false))
        body.addView(space(18))
        body.addView(sectionTitle("RECENT TRANSFERS"))
        history = label("Your transfer history will appear here.", 12f, 0xFF9AA7BA.toInt(), false)
        body.addView(history)
        body.addView(space(20))
        body.addView(sectionTitle("TOOLS"))
        body.addView(actionButton("Images  •  Videos  •  Audio  •  Documents") { openPicker() })
        body.addView(actionButton("About NOVA TRANSFER & permissions") { showAbout() })
        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
    }

    private fun setupReceiver() {
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        if (hasP2pPermission()) manager.requestPeers(channel) { list: WifiP2pDeviceList ->
                            peers.clear(); peers.addAll(list.deviceList); renderPeers()
                        }
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        manager.requestConnectionInfo(channel) { info ->
                            if (info.groupFormed && info.groupOwnerAddress != null) {
                                connectedAddress = info.groupOwnerAddress.hostAddress
                                isGroupOwner = info.isGroupOwner
                                runOnUiThread {
                                    status.text = if (isGroupOwner) "Connected • This phone is ready to receive" else "Connected • Select a file, then send to group owner"
                                }
                                if (isGroupOwner) startReceiverServer() else if (chosenFile != null) sendFile()
                            }
                        }
                    }
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val enabled = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1) == WifiP2pManager.WIFI_P2P_STATE_ENABLED
                        runOnUiThread { status.text = if (enabled) "Wi-Fi Direct is enabled" else "Turn on Wi-Fi to use nearby transfer" }
                    }
                }
            }
        }
    }

    private fun discoverPeers() {
        if (!hasP2pPermission()) { requestNeededPermissions(); return }
        status.text = "Searching for nearby devices…"
        manager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { status.text = "Discovery started. Keep the other device's NOVA TRANSFER open." }
            override fun onFailure(reason: Int) { status.text = "Discovery failed: ${reasonText(reason)}. Check Wi-Fi and permissions." }
        })
    }

    private fun renderPeers() {
        peerList.removeAllViews()
        if (peers.isEmpty()) { peerList.addView(label("No devices found yet. Scan again with both phones nearby.", 12f, 0xFF8290A5.toInt(), false)); return }
        peers.forEach { device ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(8), dp(10)); setBackgroundColor(0xFF151C28.toInt()) }
            val name = TextView(this).apply { text = "${device.deviceName}\n${deviceAddressState(device.status)}"; textSize = 13f; setTextColor(0xFFFFFFFF.toInt()); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            val connect = Button(this).apply { text = "CONNECT"; setOnClickListener { connect(device) } }
            row.addView(name); row.addView(connect); peerList.addView(row); peerList.addView(space(6))
        }
    }

    private fun connect(device: WifiP2pDevice) {
        if (!hasP2pPermission()) { requestNeededPermissions(); return }
        status.text = "Connecting to ${device.deviceName}…"
        val config = WifiP2pConfig().apply { deviceAddress = device.deviceAddress; groupOwnerIntent = 0 }
        manager.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { status.text = "Connection requested. Accept the prompt on the other phone if shown." }
            override fun onFailure(reason: Int) { status.text = "Could not connect: ${reasonText(reason)}" }
        })
    }

    private fun startReceiverServer() {
        io.execute {
            try {
                server?.close(); server = ServerSocket(8988)
                while (!server!!.isClosed) {
                    val socket = server!!.accept()
                    io.execute { receiveFile(socket) }
                }
            } catch (_: Exception) { }
        }
    }

    private fun receiveFile(socket: Socket) {
        try {
            socket.use { s ->
                val input = DataInputStream(BufferedInputStream(s.getInputStream()))
                val name = input.readUTF().replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120).ifBlank { "received_file" }
                val size = input.readLong()
                if (size < 0 || size > 20L * 1024 * 1024 * 1024) throw IllegalArgumentException("Invalid file size")
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, contentResolver.getType(Uri.parse("content://unknown/$name")) ?: "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NOVA TRANSFER")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val outUri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Cannot create destination file")
                try {
                    contentResolver.openOutputStream(outUri)?.use { output ->
                        val buffer = ByteArray(64 * 1024); var remaining = size
                        while (remaining > 0) {
                            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) throw java.io.EOFException("Transfer interrupted")
                            output.write(buffer, 0, read); remaining -= read
                            val percent = if (size == 0L) 100 else ((size - remaining) * 100 / size).toInt()
                            runOnUiThread { progress.progress = percent; status.text = "Receiving $name • $percent%" }
                        }
                    } ?: throw IllegalStateException("Cannot open destination")
                    contentResolver.update(outUri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                } catch (e: Exception) { contentResolver.delete(outUri, null, null); throw e }
                addHistory("Received: $name (${humanSize(size)})")
                runOnUiThread { progress.progress = 100; status.text = "Received $name • saved in Downloads/NOVA TRANSFER" }
            }
        } catch (e: Exception) { runOnUiThread { status.text = "Receive failed: ${e.message ?: "connection error"}" } }
    }

    private fun sendFile() {
        val uri = chosenFile ?: return
        val host = connectedAddress ?: run { status.text = "Connect to a nearby device first"; return }
        if (isGroupOwner) { status.text = "This phone is the group owner and is in receive mode. Select the other phone to send."; return }
        status.text = "Sending $chosenName…"; progress.progress = 0
        io.execute {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, 8988), 12000); socket.soTimeout = 30000
                    val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                    output.writeUTF(chosenName); output.writeLong(chosenSize)
                    contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(64 * 1024); var sent = 0L
                        while (true) {
                            val count = input.read(buffer); if (count < 0) break
                            output.write(buffer, 0, count); sent += count
                            val percent = if (chosenSize == 0L) 100 else (sent * 100 / chosenSize).toInt()
                            runOnUiThread { progress.progress = percent; status.text = "Sending $chosenName • $percent%" }
                        }
                        output.flush()
                    } ?: throw IllegalStateException("Cannot read selected file")
                }
                addHistory("Sent: $chosenName (${humanSize(chosenSize)})")
                runOnUiThread { progress.progress = 100; status.text = "Sent $chosenName" }
            } catch (e: Exception) { runOnUiThread { status.text = "Send failed: ${e.message ?: "connection error"}" } }
        }
    }

    private fun inspectFile(uri: Uri) {
        chosenFile = uri
        val cursor: Cursor? = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)
        cursor?.use { if (it.moveToFirst()) { chosenName = it.getString(0) ?: "shared_file"; chosenSize = if (it.isNull(1)) 0L else it.getLong(1) } }
        if (chosenName.isBlank()) chosenName = "shared_file"
        fileInfo.text = "$chosenName  •  ${humanSize(chosenSize)}"
        if (connectedAddress != null && !isGroupOwner) sendFile() else status.text = "File selected. Connect to a nearby device to send it."
    }

    private fun openPicker() { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, 410) }

    @Deprecated("Activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 410 && resultCode == RESULT_OK) data?.data?.let { inspectFile(it) }
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        } else if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 400)
    }

    private fun hasP2pPermission(): Boolean = if (Build.VERSION.SDK_INT >= 33) checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED else checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun showAbout() { android.app.AlertDialog.Builder(this).setTitle("NOVA TRANSFER").setMessage("Version 1.0.0\n\nTransfers use Android Wi-Fi Direct and a local TCP connection. No cloud account or mobile data is required.\n\nReceived files are saved to Downloads/NOVA TRANSFER. Keep the app open during transfers. Both devices must have Wi-Fi enabled and grant nearby-device permission.").setPositiveButton("OK", null).show() }
    private fun addHistory(line: String) { runOnUiThread { historyLines.add(0, line); while (historyLines.size > 12) historyLines.removeAt(historyLines.lastIndex); history.text = historyLines.joinToString("\n") } }
    private fun panel() = LinearLayout(this).apply { setBackgroundColor(0xFF111A29.toInt()) }
    private fun sectionTitle(s: String) = label(s, 11f, 0xFF35A7FF.toInt(), true)
    private fun label(s: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = s; textSize = size; setTextColor(color); if (bold) setTypeface(null, 1); setPadding(0, dp(5), 0, dp(5)) }
    private fun actionButton(s: String, action: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; textSize = 13f; setOnClickListener { action() } }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun humanSize(n: Long): String { if (n < 1024) return "$n B"; val units = arrayOf("KB", "MB", "GB", "TB"); var x = n.toDouble(); var i = -1; do { x /= 1024.0; i++ } while (x >= 1024 && i < units.lastIndex); return "${DecimalFormat("#.##").format(x)} ${units[i]}" }
    private fun reasonText(reason: Int) = when (reason) { WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported"; WifiP2pManager.BUSY -> "Wi-Fi Direct busy"; WifiP2pManager.ERROR -> "system error"; else -> "code $reason" }
    private fun deviceAddressState(s: Int) = when (s) { WifiP2pDevice.AVAILABLE -> "Available"; WifiP2pDevice.CONNECTED -> "Connected"; WifiP2pDevice.INVITED -> "Invited"; WifiP2pDevice.FAILED -> "Failed"; else -> "Unavailable" }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply { addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION); addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION); addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION); addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION) }
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else { @Suppress("DEPRECATION") registerReceiver(receiver, filter) }
            receiverRegistered = true
        }
    }
    override fun onPause() { super.onPause(); if (receiverRegistered) { unregisterReceiver(receiver); receiverRegistered = false } }
    override fun onDestroy() { super.onDestroy(); try { server?.close() } catch (_: Exception) {}; io.shutdownNow() }

}
