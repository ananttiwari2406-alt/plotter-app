package com.plotter.writer

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import android.webkit.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.util.UUID

@SuppressLint("MissingPermission", "SetJavaScriptEnabled")
class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private var socket: BluetoothSocket? = null
    private var pendingPick = 0
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private val spp = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private val chooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCb = null
    }

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }

    inner class Bridge {
        @JavascriptInterface fun pick(id: Int) = runOnUiThread { startPick(id) }
        @JavascriptInterface fun write(b64: String) {
            try { socket?.outputStream?.apply { write(Base64.decode(b64, Base64.DEFAULT)); flush() } }
            catch (e: Exception) { closeSocket(); js("__btClosed()") }
        }
        @JavascriptInterface fun close() = closeSocket()
        @JavascriptInterface fun save(name: String, b64: String) {
            try {
                val v = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, if (name.endsWith(".json")) "application/json" else "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download")
                }
                val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!
                contentResolver.openOutputStream(u)!!.use { it.write(Base64.decode(b64, Base64.DEFAULT)) }
                runOnUiThread { Toast.makeText(this@MainActivity, "Saved to Downloads: $name", Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this@MainActivity, "Save failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this)
        setContentView(web)
        web.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = true }
        web.addJavascriptInterface(Bridge(), "Android")
        val shim = assets.open("btserial.js").bufferedReader().readText()
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, url: String?, f: android.graphics.Bitmap?) { v.evaluateJavascript(shim, null) }
            override fun onPageFinished(v: WebView, url: String?) { v.evaluateJavascript(shim, null) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onJsConfirm(v: WebView, url: String, msg: String, r: JsResult): Boolean {
                AlertDialog.Builder(this@MainActivity).setMessage(msg).setCancelable(false)
                    .setPositiveButton("OK") { _, _ -> r.confirm() }.setNegativeButton("Cancel") { _, _ -> r.cancel() }.show(); return true
            }
            override fun onJsAlert(v: WebView, url: String, msg: String, r: JsResult): Boolean {
                AlertDialog.Builder(this@MainActivity).setMessage(msg).setPositiveButton("OK") { _, _ -> r.confirm() }
                    .setOnCancelListener { r.confirm() }.show(); return true
            }
            override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null); fileCb = cb
                chooser.launch(p.createIntent()); return true
            }
        }
        val page = if (assets.list("")?.contains("Plotter_Writer.html") == true) "Plotter_Writer.html" else "index.html"
        web.loadUrl("file:///android_asset/$page")
    }

    private fun startPick(id: Int) {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            pendingPick = id
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1); return
        }
        val ad: BluetoothAdapter? = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (ad == null || !ad.isEnabled) { fail(id, "Turn Bluetooth on first."); return }
        val devs = ad.bondedDevices.toList()
        if (devs.isEmpty()) { fail(id, "No paired devices. Pair the HC-05 in Android Bluetooth settings first (PIN 1234 or 0000)."); return }
        AlertDialog.Builder(this).setTitle("Choose plotter")
            .setItems(devs.map { "${it.name}\n${it.address}" }.toTypedArray()) { _, i ->
                Thread {
                    try {
                        closeSocket(); ad.cancelDiscovery()
                        val s = devs[i].createRfcommSocketToServiceRecord(spp)
                        s.connect(); socket = s
                        js("__btPicked($id,true,${JSONObject.quote(devs[i].name ?: "HC-05")})")
                        val buf = ByteArray(512)
                        while (true) {
                            val n = s.inputStream.read(buf)
                            if (n < 0) break
                            js("__btRx('${Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)}')")
                        }
                    } catch (e: Exception) {
                        if (socket == null) fail(id, "Could not connect: ${e.message}") else js("__btClosed()")
                    }
                }.start()
            }
            .setOnCancelListener { fail(id, "No device chosen.") }.show()
    }

    private fun fail(id: Int, msg: String) = js("__btPicked($id,false,${JSONObject.quote(msg)})")
    private fun closeSocket() { try { socket?.close() } catch (_: Exception) {}; socket = null }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(c, p, r)
        if (r.isNotEmpty() && r[0] == PackageManager.PERMISSION_GRANTED) startPick(pendingPick)
        else fail(pendingPick, "Bluetooth permission denied.")
    }
    override fun onDestroy() { closeSocket(); super.onDestroy() }
}
