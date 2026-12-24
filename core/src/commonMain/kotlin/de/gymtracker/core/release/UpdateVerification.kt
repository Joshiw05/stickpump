package de.gymtracker.core.release

import de.gymtracker.core.i18n.tr

/** Die Prüfschritte vor der Installation, in dieser Reihenfolge. */
enum class VerifyStep { HASH, PACKAGE, SIGNATURE, VERSION }

enum class StepStatus { PENDING, RUNNING, PASSED, FAILED, SKIPPED }

/**
 * Stand eines Schritts. [detail] ist ein echter Messwert oder Grund, nie Platzhalter.
 * [expected] und [actual] zeigen bei Hash und Signatur die verglichenen Fingerabdrücke.
 */
data class StepState(
    val step: VerifyStep,
    val status: StepStatus = StepStatus.PENDING,
    val detail: String = "",
    val expected: String? = null,
    val actual: String? = null,
)

/** Zustand der gesamten Prüfung für die Oberfläche. */
data class VerifyState(val steps: List<StepState> = VerifyStep.entries.map { StepState(it) }) {
    val failed: StepState? get() = steps.firstOrNull { it.status == StepStatus.FAILED }
    val finished: Boolean get() = failed != null || steps.all { it.status == StepStatus.PASSED || it.status == StepStatus.SKIPPED }
    val passed: Boolean get() = failed == null && finished

    fun with(state: StepState) = VerifyState(steps.map { if (it.step == state.step) state else it })
}

/** Ergebnis eines einzelnen Vergleichs: reine Logik, die Plattform liefert nur die Messwerte. */
data class CheckResult(val status: StepStatus, val detail: String = "", val expected: String? = null, val actual: String? = null) {
    fun toState(step: VerifyStep) = StepState(step, status, detail, expected, actual)
}

object UpdateVerification {
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    /** Liest die von GitHub gelieferte Prüfsumme ("sha256:…"). Null, wenn keine oder eine andere Art geliefert wurde. */
    fun parseSha256(digest: String?): String? {
        val d = digest?.trim()?.lowercase() ?: return null
        val hex = d.removePrefix("sha256:")
        return hex.takeIf { d.startsWith("sha256:") && HEX64.matches(it) }
    }

    /** Bytes in Kleinbuchstaben-Hex. */
    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append("0123456789abcdef"[v shr 4]); append("0123456789abcdef"[v and 0xF])
        }
    }

    /** "3fa9 c20d … 91be": Anfang und Ende genügen zum Vergleichen mit dem Auge. */
    fun short(hex: String): String = if (hex.length <= 16) hex else hex.take(8).chunked(4).joinToString(" ") + " … " + hex.takeLast(4)

    /** Ohne Prüfsumme von GitHub wird der Schritt übersprungen; die Signatur bleibt Pflicht. */
    fun checkHash(expectedDigest: String?, actualHex: String): CheckResult {
        val expected = parseSha256(expectedDigest)
            ?: return CheckResult(StepStatus.SKIPPED, tr("GitHub liefert für diese Datei keine Prüfsumme", "GitHub provides no checksum for this file"), actual = actualHex)
        return if (expected == actualHex.lowercase()) CheckResult(StepStatus.PASSED, tr("SHA-256 stimmt mit GitHub überein", "SHA-256 matches GitHub"), expected, actualHex)
        else CheckResult(StepStatus.FAILED, tr("SHA-256 weicht von der Angabe bei GitHub ab", "SHA-256 differs from what GitHub states"), expected, actualHex)
    }

    fun checkPackage(installed: String, apk: String?): CheckResult =
        if (apk == installed) CheckResult(StepStatus.PASSED, apk, installed, apk)
        else CheckResult(StepStatus.FAILED, tr("Paketname passt nicht zur installierten App", "Package name does not match the installed app"), installed, apk)

    /**
     * Signatur: Die Zertifikate (SHA-256 je Zertifikat, als Hex) der APK müssen genau die der installierten App sein.
     * Eine leere Menge besteht nie.
     */
    fun checkSignature(installedSigners: Set<String>, apkSigners: Set<String>): CheckResult {
        val inst = installedSigners.map { it.lowercase() }.toSet()
        val apk = apkSigners.map { it.lowercase() }.toSet()
        val e = inst.minOrNull()
        val a = apk.minOrNull()
        return when {
            apk.isEmpty() -> CheckResult(StepStatus.FAILED, tr("Die APK ist nicht signiert", "The APK is not signed"), e, null)
            inst.isEmpty() -> CheckResult(StepStatus.FAILED, tr("Die Signatur der installierten App ist nicht lesbar", "The installed app's signature cannot be read"), null, a)
            inst == apk -> CheckResult(StepStatus.PASSED, tr("Gleicher Signaturschlüssel wie die installierte App", "Same signing key as the installed app"), e, a)
            else -> CheckResult(StepStatus.FAILED, tr("Anderer Signaturschlüssel als die installierte App", "Different signing key than the installed app"), e, a)
        }
    }

    fun checkVersion(installedCode: Long, apkCode: Long): CheckResult =
        if (apkCode > installedCode) CheckResult(StepStatus.PASSED, tr("Build $apkCode ist neuer als $installedCode", "Build $apkCode is newer than $installedCode"))
        else CheckResult(StepStatus.FAILED, tr("Build $apkCode ist nicht neuer als $installedCode", "Build $apkCode is not newer than $installedCode"))
}
