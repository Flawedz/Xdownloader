package com.example.xdownloader

import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.floor

class MainActivity : AppCompatActivity() {

    private lateinit var etUrl: EditText
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        tvStatus = findViewById(R.id.tvStatus)
        val btn: Button = findViewById(R.id.btnDownload)

        btn.setOnClickListener {
            startDownload(etUrl.text.toString().trim())
        }

        handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            val link = Regex("https?://\\S+").find(text)?.value ?: text
            etUrl.setText(link)
            startDownload(link)
        }
    }

    private fun startDownload(link: String) {
        val id = Regex("status/(\\d+)").find(link)?.groupValues?.get(1)
        if (id == null) {
            toast("Link tweet tidak valid")
            return
        }

        tvStatus.text = "Mengambil data tweet..."

        Thread {
            try {
                val json = httpGet(
                    "https://cdn.syndication.twimg.com/tweet-result" +
                        "?id=$id&token=${token(id)}&lang=en"
                )
                val videoUrl = findBestMp4(JSONObject(json))

                runOnUiThread {
                    if (videoUrl == null) {
                        tvStatus.text = "Tidak ada video di tweet ini"
                    } else {
                        enqueueDownload(videoUrl, id)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { tvStatus.text = "Gagal: ${e.message}" }
            }
        }.start()
    }

    private fun findBestMp4(tweet: JSONObject): String? {
        val media = tweet.optJSONArray("mediaDetails") ?: return null
        var bestUrl: String? = null
        var bestBitrate = -1

        for (i in 0 until media.length()) {
            val m = media.getJSONObject(i)
            if (m.optString("type") != "video") continue
            val variants = m.getJSONObject("video_info").getJSONArray("variants")

            for (j in 0 until variants.length()) {
                val v = variants.getJSONObject(j)
                if (v.optString("content_type") != "video/mp4") continue
                val bitrate = v.optInt("bitrate", 0)
                if (bitrate > bestBitrate) {
                    bestBitrate = bitrate
                    bestUrl = v.getString("url")
                }
            }
        }
        return bestUrl
    }

    private fun enqueueDownload(url: String, id: String) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Video X $id")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "x_$id.mp4")

        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)

        tvStatus.text = "Download dimulai, cek notifikasi."
        toast("Download dimulai")
    }

    private fun httpGet(urlStr: String): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
        )
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        try {
            if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun token(id: String): String {
        val x = (id.toDouble() / 1e15) * PI
        val intPart = floor(x).toLong()
        var frac = x - intPart

        val sb = StringBuilder(java.lang.Long.toString(intPart, 36))
        if (frac > 0) {
            sb.append('.')
            var n = 0
            while (frac > 0 && n < 12) {
                frac *= 36
                val d = floor(frac).toInt()
                sb.append(Character.forDigit(d, 36))
                frac -= d
                n++
            }
        }
        return sb.toString().replace(Regex("(0+|\\.)"), "")
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
