package com.pungcha.pitchspeed

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * 측정 기록(녹화 영상 + 기록 json)을 휴대폰의 '다운로드/구속측정기' 폴더에 저장하고,
 * 공유 창으로 보낼 수 있게 한다. 웹 화면에서 조각(base64)으로 나눠 보내 준다.
 */
object Recorder {
    private const val FOLDER = "구속측정기"
    private val temp = HashMap<String, File>()

    @Synchronized fun begin(a: Activity, name: String) {
        val dir = File(a.cacheDir, "rec").apply { mkdirs() }
        val f = File(dir, name)
        f.delete()
        temp[name] = f
    }

    @Synchronized fun append(name: String, b64: String) {
        val f = temp[name] ?: return
        FileOutputStream(f, true).use { it.write(Base64.decode(b64, Base64.DEFAULT)) }
    }

    @Synchronized fun finish(a: Activity, name: String, mime: String): String {
        val f = temp.remove(name) ?: return ""
        return try {
            val uri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
                }
                val u = a.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return ""
                a.contentResolver.openOutputStream(u)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                u
            } else {
                // 안드로이드 9 이하: 앱 전용 다운로드 폴더
                val dir = File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FOLDER).apply { mkdirs() }
                val out = File(dir, name)
                f.copyTo(out, overwrite = true)
                FileProvider.getUriForFile(a, "${a.packageName}.files", out)
            }
            f.delete()
            uri.toString()
        } catch (e: Exception) {
            f.delete(); ""
        }
    }

    fun share(a: Activity, uris: List<String>) {
        if (uris.isEmpty()) return
        val list = ArrayList(uris.map { Uri.parse(it) })
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, list)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            a.startActivity(Intent.createChooser(i, "측정 기록 보내기"))
        } catch (e: Exception) {
            Toast.makeText(a, "보낼 앱을 찾지 못했어요. 다운로드/구속측정기 폴더에서 직접 보내 주세요.", Toast.LENGTH_LONG).show()
        }
    }
}
