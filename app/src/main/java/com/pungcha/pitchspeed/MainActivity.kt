package com.pungcha.pitchspeed

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import java.util.Locale

/**
 * 측정기 화면(assets/index.html)을 앱 안에서 연다.
 * - https://appassets.androidplatform.net 주소로 열어야 웹 화면에서 카메라를 켤 수 있다.
 * - 웹뷰에는 음성 기능이 없어서, 구속을 말하는 건 안드로이드 TTS로 대신한다.
 */
class MainActivity : Activity() {

    private lateinit var web: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingCamera: PermissionRequest? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    companion object {
        private const val REQ_CAMERA = 1
        private const val REQ_FILE = 2
        private const val START_URL = "https://appassets.androidplatform.net/assets/index.html"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 측정하는 동안 화면이 꺼지지 않게
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.parseColor("#0f1412")
        window.navigationBarColor = Color.parseColor("#0f1412")

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale.KOREAN) ?: TextToSpeech.LANG_NOT_SUPPORTED
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    runOnUiThread {
                        Toast.makeText(this, "휴대폰에 한국어 음성이 없어서 구속을 말해 줄 수 없어요.\n설정 → 텍스트 음성 변환에서 한국어를 받아 주세요.", Toast.LENGTH_LONG).show()
                    }
                }
                tts?.setSpeechRate(1.1f)
                ttsReady = true
            } else {
                runOnUiThread { Toast.makeText(this, "음성 기능을 켤 수 없어요", Toast.LENGTH_LONG).show() }
            }
        }

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#0f1412"))
        setContentView(web)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
        }
        web.addJavascriptInterface(Bridge(), "AndroidApp")

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)
        }

        web.webChromeClient = object : WebChromeClient() {
            // 웹 화면이 카메라를 달라고 하면: 안드로이드 권한부터 받고 허락
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (!request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                        request.deny(); return@runOnUiThread
                    }
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    } else {
                        pendingCamera = request
                        requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
                    }
                }
            }

            // '영상 선택하기' / '바로 촬영하기'
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                val intent = if (params.isCaptureEnabled) Intent(MediaStore.ACTION_VIDEO_CAPTURE)
                             else params.createIntent()
                return try {
                    startActivityForResult(intent, REQ_FILE); true
                } catch (e: Exception) {
                    fileCallback = null; false
                }
            }
        }

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(START_URL)
    }

    override fun onResume() {
        super.onResume()
        // 켤 때마다 새 버전이 있는지 조용히 확인
        Updater.checkOnStart(this)
    }

    inner class Bridge {
        @JavascriptInterface
        fun version(): String = Updater.currentName(this@MainActivity)

        @JavascriptInterface
        fun checkUpdate() { runOnUiThread { Updater.check(this@MainActivity, silent = false) } }

        // ---- 측정 기록 저장: 다운로드/구속측정기 폴더 ----
        @JavascriptInterface
        fun fileBegin(name: String) { Recorder.begin(this@MainActivity, name) }

        @JavascriptInterface
        fun fileAppend(name: String, b64: String) { Recorder.append(name, b64) }

        /** 저장된 위치(공유용 주소)를 돌려준다. 실패하면 "" */
        @JavascriptInterface
        fun fileFinish(name: String, mime: String): String = Recorder.finish(this@MainActivity, name, mime)

        @JavascriptInterface
        fun shareFiles(list: String) { runOnUiThread { Recorder.share(this@MainActivity, list.split('|').filter { it.isNotBlank() }) } }

        @JavascriptInterface
        fun speak(text: String) {
            runOnUiThread {
                if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "speed")
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA) {
            val req = pendingCamera ?: return
            pendingCamera = null
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
                req.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
            else req.deny()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
            fileCallback = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onPause() {
        super.onPause()
        // 앱을 내리면 카메라도 꺼지게
        web.evaluateJavascript("window.__appPause && window.__appPause()", null)
    }

    override fun onDestroy() {
        tts?.shutdown()
        web.destroy()
        super.onDestroy()
    }
}
