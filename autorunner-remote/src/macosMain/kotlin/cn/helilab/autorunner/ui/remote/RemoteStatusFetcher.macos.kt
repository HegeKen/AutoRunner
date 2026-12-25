package cn.helilab.autorunner.ui.remote

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestUseProtocolCachePolicy
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * macOS 原生实现：用 `NSURLSession` 发一次 GET。
 *
 * 与 JVM 版本的行为保持一致——超时由请求的 `timeoutInterval` 控制，协程被取消
 * 时主动 `cancel()` 掉任务，避免把长轮询留成僵尸连接。
 *
 * 桌面（JVM）实现依赖 `HttpURLConnection`，Kotlin/Native 不可用，因此单独实现。
 */
@OptIn(ExperimentalForeignApi::class)
internal actual suspend fun fetchRemoteStatusText(url: String, readTimeoutMs: Int): String {
    val nsUrl = NSURL.URLWithString(url) ?: error("无效的状态页地址：$url")
    // GET 是 NSURLRequest 的默认方法，只需要带上超时；Accept 头对状态页没有影响。
    val request = NSMutableURLRequest.requestWithURL(
        URL = nsUrl,
        cachePolicy = NSURLRequestUseProtocolCachePolicy,
        timeoutInterval = readTimeoutMs / 1_000.0,
    )

    return suspendCancellableCoroutine { continuation ->
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            val http = response as? NSHTTPURLResponse
            when {
                error != null ->
                    continuation.resumeWithException(
                        IllegalStateException(error.localizedDescription),
                    )

                http != null && http.statusCode.toInt() !in 200..299 ->
                    continuation.resumeWithException(
                        IllegalStateException("对方返回 HTTP ${http.statusCode}"),
                    )

                else -> {
                    val text = data
                        ?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding) }
                        ?.toString()
                        .orEmpty()
                    continuation.resume(text)
                }
            }
        }
        continuation.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}
