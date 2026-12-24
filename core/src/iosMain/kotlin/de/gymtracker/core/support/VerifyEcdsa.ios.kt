package de.gymtracker.core.support

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFBooleanTrue
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecKeyCreateWithData
import platform.Security.SecKeyVerifySignature
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPublic
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeECSECPrimeRandom
import platform.Security.kSecKeyAlgorithmECDSASignatureMessageX962SHA256

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toRetainedCFData() = CFBridgingRetain(
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) },
)

@OptIn(ExperimentalForeignApi::class)
internal actual fun verifyEcdsaP256(publicKeyPoint: ByteArray, message: ByteArray, signatureDer: ByteArray): Boolean {
    val attrs = CFDictionaryCreateMutable(null, 2, null, null)
    CFDictionarySetValue(attrs, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
    CFDictionarySetValue(attrs, kSecAttrKeyClass, kSecAttrKeyClassPublic)
    val keyData = publicKeyPoint.toRetainedCFData()
    val msg = message.toRetainedCFData()
    val sig = signatureDer.toRetainedCFData()
    try {
        val key = SecKeyCreateWithData(keyData as platform.CoreFoundation.CFDataRef?, attrs, null) ?: return false
        try {
            return SecKeyVerifySignature(
                key, kSecKeyAlgorithmECDSASignatureMessageX962SHA256,
                msg as platform.CoreFoundation.CFDataRef?, sig as platform.CoreFoundation.CFDataRef?, null,
            )
        } finally {
            CFRelease(key)
        }
    } finally {
        CFRelease(keyData); CFRelease(msg); CFRelease(sig); CFRelease(attrs)
    }
}
