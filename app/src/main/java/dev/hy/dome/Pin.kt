package dev.hy.dome

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.mutableStateMapOf
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

sealed interface PinResult {
    object Ok : PinResult
    /** Неверный PIN. [waitSec] > 0, если включилась пауза. */
    data class Wrong(val waitSec: Int) : PinResult
    /** Ввод временно заблокирован. */
    data class Wait(val sec: Int) : PinResult
}

/**
 * PIN хранится только как PBKDF2-хэш с солью в приватных настройках приложения.
 * Код восстановления тоже хранится хэшем и показывается один раз.
 */
object PinStore {
    private const val ITER = 100_000
    private val rnd = SecureRandom()
    private fun p(ctx: Context) = ctx.getSharedPreferences("pin", Context.MODE_PRIVATE)

    private fun salt(): ByteArray = ByteArray(16).also { rnd.nextBytes(it) }
    private fun hash(secret: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(secret.toCharArray(), salt, ITER, 256)).encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String?) = if (s == null) ByteArray(0) else Base64.decode(s, Base64.NO_WRAP)

    fun isSet(ctx: Context) = p(ctx).contains("hash")

    fun bioEnabled(ctx: Context) = p(ctx).getBoolean("bio", false)
    fun setBio(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("bio", on).apply()

    /** Устанавливает новый PIN и возвращает новый код восстановления (показать один раз). */
    fun set(ctx: Context, pin: String): String {
        val s = salt()
        val code = newCode()
        val rs = salt()
        p(ctx).edit()
            .putString("salt", b64(s)).putString("hash", b64(hash(pin, s)))
            .putString("rsalt", b64(rs)).putString("rhash", b64(hash(normalize(code), rs)))
            .putInt("fails", 0).putLong("until", 0L)
            .apply()
        return code
    }

    fun clear(ctx: Context) {
        p(ctx).edit().remove("hash").remove("salt").remove("rhash").remove("rsalt")
            .putInt("fails", 0).putLong("until", 0L).apply()
    }

    fun verify(ctx: Context, pin: String): PinResult {
        val pr = p(ctx)
        val now = System.currentTimeMillis()
        val until = pr.getLong("until", 0L)
        if (until > now) return PinResult.Wait(((until - now + 999) / 1000).toInt())
        val ok = MessageDigest.isEqual(hash(pin, unb64(pr.getString("salt", null))), unb64(pr.getString("hash", null)))
        if (ok) {
            pr.edit().putInt("fails", 0).putLong("until", 0L).apply()
            return PinResult.Ok
        }
        val fails = pr.getInt("fails", 0) + 1
        var wait = 0
        if (fails >= 3) wait = minOf(30L shl (fails - 3).coerceAtMost(5), 900L).toInt()
        pr.edit().putInt("fails", fails)
            .putLong("until", if (wait > 0) now + wait * 1000L else 0L).apply()
        recordFail(ctx)
        return PinResult.Wrong(wait)
    }

    fun verifyRecovery(ctx: Context, code: String): Boolean {
        val pr = p(ctx)
        val h = unb64(pr.getString("rhash", null))
        if (h.isEmpty()) return false
        return MessageDigest.isEqual(hash(normalize(code), unb64(pr.getString("rsalt", null))), h)
    }

    // --- журнал неудачных попыток (только время и счётчик) ---
    private fun recordFail(ctx: Context) {
        val pr = p(ctx)
        val log = (pr.getString("log", "") ?: "").split(",").filter { it.isNotBlank() }.takeLast(19)
        pr.edit().putString("log", (log + System.currentTimeMillis().toString()).joinToString(",")).apply()
    }

    fun failLog(ctx: Context): List<Long> =
        (p(ctx).getString("log", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }.reversed()

    fun clearLog(ctx: Context) = p(ctx).edit().remove("log").apply()

    private fun normalize(code: String) = code.uppercase().filter { it.isLetterOrDigit() }

    private fun newCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val raw = (1..12).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
        return raw.chunked(4).joinToString("-")
    }
}

/** Какие закрытые папки сейчас открыты. Хранится только в памяти и сбрасывается при блокировке экрана. */
object LockSession {
    private val opened = mutableStateMapOf<Long, Long>()

    fun unlock(id: Long) { opened[id] = System.currentTimeMillis() }

    fun isOpen(id: Long, autoMin: Int): Boolean {
        val t = opened[id] ?: return false
        if (autoMin > 0 && System.currentTimeMillis() - t > autoMin * 60_000L) return false
        return true
    }

    fun lock(id: Long) { opened.remove(id) }
    fun clear() = opened.clear()
}
