package com.astr4.novatransfer

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.*
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.net.wifi.p2p.*
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 13, 21)
    private val panel = Color.rgb(22, 27, 39)
    private val blue = Color.rgb(42, 160, 255)
    private val muted = Color.rgb(151, 162, 179)
    private val white = Color.WHITE
    private val tabs = listOf("Apps", "Photos", "Videos", "Music", "Files")
    private var activeTab = "Apps"
    private val selected = linkedMapOf<Uri, String>()
    private lateinit var content: LinearLayout
    private lateinit var tabRow: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var wifiManager: WifiP2pManager
    private lateinit var channel: WifiP2pManager.Channel
    private var receiver: BroadcastReceiver? = null
    private var server: ServerSocket? = null
    private val io = Executors.newSingleThreadExecutor()
    private var peers: List<WifiP2pDevice> = emptyList()
    private var connectedOwnerAddress: String? = null

    private val permissionRequest = 701
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifiManager = getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        channel = wifiManager.initialize(this, mainLooper, null)
        buildShell()
        requestMediaPermissionsIfNeeded()
        registerP2pReceiver()
        showCategory(activeTab)
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(14))
        }
        val brand = TextView(this).apply {
            text = "NOVA\nTRANSFER"
            textSize = 24f
            setTextColor(white)
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val share = TextView(this).apply {
            text = "●  LOCAL SHARE"
            textSize = 12f
            setTextColor(blue)
        }
        header.addView(brand)
        header.addView(share)
        root.addView(header)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(Color.rgb(17, 29, 48))
        }
        hero.addView(label("TRANSFER WITHOUT LIMITS", 12f, blue, true))
        hero.addView(space(10))
        hero.addView(label("Share anything.\nAt local-network speed.", 25f, white, true))
        hero.addView(space(8))
        hero.addView(label("Send apps, photos, videos, music and files between nearby Android devices.", 14f, muted, false))
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(panel)
        }
        root.addView(tabRow)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(8))
        }
        val scroll = ScrollView(this)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }
        val send = actionButton("SEND", blue) { if (selected.isEmpty()) toast("Select at least one item") else startDiscovery() }
        val receive = actionButton("RECEIVE", Color.rgb(35, 111, 82)) { startHosting() }
        bottom.addView(send, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })
        bottom.addView(receive, LinearLayout.LayoutParams(0, dp(52), 1f).apply { leftMargin = dp(6) })
        root.addView(bottom)
        statusText = label("Ready to share • Wi-Fi Direct", 12f, muted, false)
        statusText.gravity = Gravity.CENTER
        root.addView(statusText)
        setContentView(root)
        renderTabs()
    }

    private fun renderTabs() {
        tabRow.removeAllViews()
        tabs.forEach { tab ->
            val item = TextView(this).apply {
                text = tab
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(if (tab == activeTab) white else muted)
                setPadding(dp(4), dp(14), dp(4), dp(14))
                if (tab == activeTab) setBackgroundColor(Color.rgb(25, 104, 165))
                setOnClickListener {
                    activeTab = tab
                    selected.clear()
                    renderTabs()
                    showCategory(tab)
                }
            }
            tabRow.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun showCategory(category: String) {
        content.removeAllViews()
        content.addView(label(category.uppercase(), 13f, blue, true))
        content.addView(space(8))
        val description = when (category) {
            "Apps" -> "Installed applications on this device"
            "Photos" -> "Browse image files on this device"
            "Videos" -> "Browse video files on this device"
            "Music" -> "Your music and audio files"
            else -> "Documents, downloads and other files"
        }
        content.addView(label(description, 13f, muted, false))
        content.addView(space(12))
        val search = EditText(this).apply {
            hint = "Search $category"
            setHintTextColor(muted)
            setTextColor(white)
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(panel)
        }
        content.addView(search)
        content.addView(space(10))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(list)
        val items = loadItems(category)
        fun render(filter: String = "") {
            list.removeAllViews()
            val filtered = items.filter { it.second.contains(filter, true) }
            if (filtered.isEmpty()) {
                list.addView(label(if (items.isEmpty()) "No $category found on this device." else "No matching items.", 14f, muted, false))
            }
            filtered.forEach { (uri, name) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    setBackgroundColor(panel)
                }
                val icon = TextView(this).apply {
                    text = when (category) {
                        "Photos" -> "▧"
                        "Videos" -> "▶"
                        "Music" -> "♫"
                        "Apps" -> "▣"
                        else -> "▤"
                    }
                    textSize = 23f
                    setTextColor(blue)
                    gravity = Gravity.CENTER
                }
                val title = TextView(this).apply {
                    text = name
                    textSize = 14f
                    setTextColor(white)
                    maxLines = 2
                }
                val check = CheckBox(this).apply {
                    buttonTintList = android.content.res.ColorStateList.valueOf(blue)
                    isChecked = selected.containsKey(uri)
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) selected[uri] = name else selected.remove(uri)
                        statusText.text = "${selected.size} item(s) selected"
                    }
                }
                row.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))
                row.addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(10) })
                row.addView(check)
                row.setOnClickListener { check.isChecked = !check.isChecked }
                list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
            }
        }
        render()
        search.addTextChangedListener(SimpleTextWatcher { render(it) })
    }

    private fun loadItems(category: String): List<Pair<Uri, String>> {
        if (category == "Apps") {
            return try {
                packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                    .filter { packageManager.getLaunchIntentForPackage(it.packageName) != null }
                    .map { Uri.parse("package:${it.packageName}") to packageManager.getApplicationLabel(it).toString() }
                    .sortedBy { it.second.lowercase() }
            } catch (_: Exception) { emptyList() }
        }
        val (collection, projection, sort) = when (category) {
            "Photos" -> Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME), "${MediaStore.Images.Media.DATE_ADDED} DESC")
            "Videos" -> Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME), "${MediaStore.Video.Media.DATE_ADDED} DESC")
            "Music" -> Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME), "${MediaStore.Audio.Media.DATE_ADDED} DESC")
            else -> Triple(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME), "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")
        }
        val result = mutableListOf<Pair<Uri, String>>()
        try {
            contentResolver.query(collection, projection, null, null, sort)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(projection[0])
                val nameCol = c.getColumnIndexOrThrow(projection[1])
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "Unnamed file"
                    val uri = Uri.withAppendedPath(collection, id.toString())
                    if (category != "Files" || name.contains(".")) result.add(uri to name)
                }
            }
        } catch (_: SecurityException) { }
        return result
    }

    private fun requestMediaPermissionsIfNeeded() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            permissions += Manifest.permission.READ_MEDIA_IMAGES
            permissions += Manifest.permission.READ_MEDIA_VIDEO
            permissions += Manifest.permission.READ_MEDIA_AUDIO
            if (Build.VERSION.SDK_INT >= 34) permissions += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            permissions += Manifest.permission.NEARBY_WIFI_DEVICES
            permissions += Manifest.permission.POST_NOTIFICATIONS
        } else {
            permissions += Manifest.permission.READ_EXTERNAL_STORAGE
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
        }
        val missing = permissions.distinct().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Allow NOVA TRANSFER access")
                .setMessage("Allow media access so NOVA TRANSFER can display your apps and files. Nearby devices access is used to discover and connect to another phone for local sharing. Files are transferred directly between devices.")
                .setPositiveButton("Continue") { _, _ -> requestPermissions(missing.toTypedArray(), permissionRequest) }
                .setNegativeButton("Not now", null)
                .show()
        }
    }

    private fun registerP2pReceiver() {
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                        statusText.text = if (state == WifiP2pManager.WIFI_P2P_STATE_ENABLED) "Wi-Fi Direct is enabled" else "Turn on Wi-Fi to use local sharing"
                    }
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        if (hasNearbyPermission()) wifiManager.requestPeers(channel) { list ->
                            peers = list.deviceList.toList()
                            showPeerPicker()
                        }
                    }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        wifiManager.requestConnectionInfo(channel) { info ->
                            if (info.groupFormed && info.isGroupOwner) {
                                startReceiverServer()
                            } else if (info.groupFormed) {
                                connectedOwnerAddress = info.groupOwnerAddress.hostAddress
                                sendSelected()
                            }
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
    }

    private fun hasNearbyPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED

    private fun startHosting() {
        if (!hasNearbyPermission()) { requestMediaPermissionsIfNeeded(); toast("Allow Nearby devices, then tap RECEIVE again"); return }
        statusText.text = "Starting local receive room…"
        wifiManager.createGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { statusText.text = "Receive room ready. Other phone: tap SEND and find this device." }
            override fun onFailure(reason: Int) { statusText.text = "Could not create room. Check Wi-Fi and Nearby devices permission."; toast("Wi-Fi Direct error: $reason") }
        })
    }

    private fun startDiscovery() {
        if (!hasNearbyPermission()) { requestMediaPermissionsIfNeeded(); toast("Allow Nearby devices, then tap SEND again"); return }
        if (selected.isEmpty()) { toast("Select files first"); return }
        statusText.text = "Searching for nearby NOVA TRANSFER devices…"
        wifiManager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { statusText.text = "Searching for nearby devices…" }
            override fun onFailure(reason: Int) { statusText.text = "Discovery failed. Check Wi-Fi and permissions."; toast("Discovery error: $reason") }
        })
        wifiManager.requestPeers(channel) { list -> peers = list.deviceList.toList(); showPeerPicker() }
    }

    private fun showPeerPicker() {
        if (peers.isEmpty()) return
        val names = peers.map { "${it.deviceName.ifBlank { "Android device" }}  •  ${if (it.status == WifiP2pDevice.CONNECTED) "Connected" else "Available"}" }.toTypedArray()
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle("Choose receiving device")
                .setItems(names) { _, which ->
                    val config = WifiP2pConfig().apply { deviceAddress = peers[which].deviceAddress }
                    statusText.text = "Connecting to ${peers[which].deviceName}…"
                    wifiManager.connect(channel, config, object : WifiP2pManager.ActionListener {
                        override fun onSuccess() { statusText.text = "Connecting… keep both phones nearby." }
                        override fun onFailure(reason: Int) { toast("Connection failed: $reason") }
                    })
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun startReceiverServer() {
        if (server != null) return
        io.execute {
            try {
                server = ServerSocket(8988)
                runOnUiThread { statusText.text = "Ready to receive files from nearby device." }
                while (!server!!.isClosed) {
                    val socket = server!!.accept()
                    receiveFiles(socket)
                }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Receive room closed." }
            }
        }
    }

    private fun receiveFiles(socket: Socket) {
        socket.use { s ->
            val input = DataInputStream(BufferedInputStream(s.getInputStream()))
            val count = input.readInt()
            var received = 0
            repeat(count.coerceIn(0, 500)) {
                val name = input.readUTF().take(240)
                val size = input.readLong().coerceAtLeast(0)
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var remaining = size
                        while (remaining > 0) {
                            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 29) {
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        contentResolver.update(uri, values, null, null)
                    }
                    received++
                }
            }
            runOnUiThread { statusText.text = "Received $received file(s) in Downloads/NOVA TRANSFER." }
        }
    }

    private fun sendSelected() {
        val address = connectedOwnerAddress ?: run { toast("Connect to a receiving device first"); return }
        val entries = selected.toList()
        io.execute {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(address, 8988), 12000)
                    val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                    out.writeInt(entries.size)
                    entries.forEach { (uri, name) ->
                        val source = if (uri.scheme == "package") {
                            val packageName = uri.schemeSpecificPart
                            val appInfo = packageManager.getApplicationInfo(packageName, 0)
                            java.io.FileInputStream(appInfo.sourceDir)
                        } else {
                            contentResolver.openInputStream(uri)
                        } ?: throw IllegalStateException("Cannot read $name")
                        val bytes = source.use { it.readBytes() }
                        out.writeUTF(if (name.endsWith(".apk", true)) name else if (uri.scheme == "package") "$name.apk" else name)
                        out.writeLong(bytes.size.toLong())
                        out.write(bytes)
                        out.flush()
                    }
                    runOnUiThread { statusText.text = "Sent ${entries.size} file(s) successfully." }
                }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Transfer failed: ${e.message ?: "connection lost"}" }
            }
        }
    }

    private fun actionButton(text: String, color: Int, action: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(white)
        gravity = Gravity.CENTER
        setTypeface(null, android.graphics.Typeface.BOLD)
        setBackgroundColor(color)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { action() }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        try { receiver?.let { unregisterReceiver(it) } } catch (_: Exception) { }
        try { server?.close() } catch (_: Exception) { }
        io.shutdownNow()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            showCategory(activeTab)
            if (!hasNearbyPermission()) toast("Nearby devices permission is needed for Wi-Fi Direct sharing.")
        }
    }
}

private class SimpleTextWatcher(val changed: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { changed(s?.toString() ?: "") }
    override fun afterTextChanged(s: android.text.Editable?) {}
}


