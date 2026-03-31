package com.starmoor.sensedark.net

import android.content.Context
import android.os.Build
import com.starmoor.sensedark.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 联网检查更新：定期拉取发布点的最新版本号（结果存本地），同时上报本机版本信息
 * （app/ver/os/uid；uid 为本机首启生成的随机值，非硬件 ID）。
 * tag = HMAC-SHA256(salt, uid) 前 16 hex，salt 随版本更换（服务端登记同一份）。
 *
 * 节奏：首查在首启后 30min~3h 随机；此后每次成功联网 24~72h 随机、全程失败 1~3h 重试
 * ——无固定周期可观察。挂在 SenseDarkService 协程域（服务常驻、START_STICKY 自愈）。
 * 任何异常静默吞掉，绝不影响主流程。
 */
object UpdateCheck {

    private const val LATEST_URL = "https://repo.rusti.cc/android/latest.txt"
    private const val PING_ENDPOINT = "https://t.rusti.cc/v1/ping"
    private const val APP = "sensedark"
    private const val SALT = "a848fc120a3155c9948e8c072579b193" // 与服务端登记的 1.0.1 salt 一致；发版必换并同步登记

    private const val FIRST_MIN = 30 * 60L
    private const val FIRST_MAX = 3 * 3600L
    private const val CHECK_MIN = 24 * 3600L
    private const val CHECK_MAX = 72 * 3600L
    private const val RETRY_MIN = 3600L
    private const val RETRY_MAX = 3 * 3600L

    private const val PREFS = "uc"
    private const val K_UID = "uid"
    private const val K_AT = "at"
    private const val K_LATEST = "latest"

    private val rng = SecureRandom()

    fun start(scope: CoroutineScope, context: Context) {
        scope.launch(Dispatchers.IO) { run(context) }
    }

    private suspend fun run(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        while (true) {
            val now = System.currentTimeMillis() / 1000
            var uid = prefs.getString(K_UID, null)
            if (uid == null) {
                // 首启：生成随机 uid，首次检查定在 30min~3h 后的随机点
                uid = newUid()
                prefs.edit()
                    .putString(K_UID, uid)
                    .putLong(K_AT, now + rand(FIRST_MIN, FIRST_MAX))
                    .apply()
            }

            if (now >= prefs.getLong(K_AT, 0)) {
                val latest = fetchLatest()
                val ok = sendPing(uid)
                // 任一请求到达即视为在线：正常间隔 24~72h；全失败 1~3h 后重试
                prefs.edit().apply {
                    if (latest != null) putString(K_LATEST, latest)
                    putLong(K_AT, now + if (latest != null || ok) rand(CHECK_MIN, CHECK_MAX) else rand(RETRY_MIN, RETRY_MAX))
                }.apply()
            }
            delay(rand(50 * 60, 70 * 60) * 1000L) // 50~70min 后醒来核对是否到期
        }
    }

    private fun fetchLatest(): String? = runCatching {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            if (conn.responseCode != 200) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
                .trim()
                .take(32)
                .ifEmpty { null }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun sendPing(uid: String): Boolean = runCatching {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SALT.toByteArray(Charsets.US_ASCII), "HmacSHA256"))
        val tag = mac.doFinal(uid.toByteArray(Charsets.US_ASCII))
            .joinToString("") { "%02x".format(it) }
            .take(16)

        val os = "android-" + (Build.VERSION.RELEASE.ifEmpty { Build.VERSION.SDK_INT.toString() })
        val body = JSONObject()
            .put("app", APP)
            .put("ver", BuildConfig.VERSION_NAME)
            .put("os", os.take(32))
            .put("uid", uid)
            .put("tag", tag)
            .toString()
            .toByteArray(Charsets.US_ASCII)

        val conn = URL(PING_ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            conn.responseCode // 端点恒 204：拿到任何响应码即送达
        } finally {
            conn.disconnect()
        }
    }.isSuccess

    private fun newUid(): String {
        val bytes = ByteArray(16)
        rng.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun rand(lo: Long, hi: Long): Long = lo + (rng.nextLong() and Long.MAX_VALUE) % (hi - lo + 1)
}
