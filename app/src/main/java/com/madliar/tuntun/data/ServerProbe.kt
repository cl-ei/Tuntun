package com.madliar.tuntun.data

import com.madliar.tuntun.AppConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 服务器连接探测的状态，同时也是首页展示的 UI 状态。 */
sealed interface ProbeState {
    data object Idle : ProbeState
    data object Checking : ProbeState
    data class Online(val httpCode: Int, val elapsedMs: Long) : ProbeState
    data class Offline(val reason: String) : ProbeState
}

/**
 * 一个极简的连通性探测：请求后端公开的 /manifest.json。
 *
 * 这个接口不需要登录，只要 NAS 后端本身活着就会返回 200。
 * 先用它验证 HTTPS、网络权限和服务器地址都配通了，
 * 后续接入登录时会换成真正的业务请求。
 */
object ServerProbe {
    private const val PROBE_PATH = "/manifest.json"
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 8_000

    suspend fun check(baseUrl: String): ProbeState = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        var connection: HttpURLConnection? = null
        try {
            val url = URL(baseUrl.trimEnd('/') + PROBE_PATH)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Tuntun-Android/${AppConfig.VERSION_NAME}")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                ProbeState.Online(
                    httpCode = code,
                    elapsedMs = System.currentTimeMillis() - startedAt,
                )
            } else {
                ProbeState.Offline("HTTP $code")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProbeState.Offline(e.message ?: e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }
}
