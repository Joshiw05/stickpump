package de.gymtracker.data.nutrition

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.HTTPBody
import platform.Foundation.HTTPMethod
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataUsingEncoding
import platform.Foundation.setTimeoutInterval
import platform.Foundation.setValue

/** POST mit JSON-Körper über NSURLSession. Nur https. */
@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
internal object IosJsonPoster : JsonPoster {
    override suspend fun post(url: String, body: String): HttpReply = suspendCancellableCoroutine { cont ->
        require(url.startsWith("https://")) { "https only" }
        val request = NSMutableURLRequest(uRL = checkNotNull(NSURL.URLWithString(url)))
        request.HTTPMethod = "POST"
        request.setTimeoutInterval(20.0)
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type")
        request.setValue("application/json", forHTTPHeaderField = "Accept")
        request.setValue("Stickpump-App", forHTTPHeaderField = "User-Agent")
        request.HTTPBody = NSString.create(string = body).dataUsingEncoding(NSUTF8StringEncoding)
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt()
            if (data == null || code == null) cont.resumeWithException(NetworkException())
            else cont.resume(HttpReply(code, NSString.create(data, NSUTF8StringEncoding)?.toString().orEmpty()))
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }
}
