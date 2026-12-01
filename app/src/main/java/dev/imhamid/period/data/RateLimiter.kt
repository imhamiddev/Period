package dev.imhamid.period.data

/** Minimum password length, used by every screen that sets a password (and mirrored in the Supabase Auth policy). */
const val PASSWORD_MIN = 8

/** Returns an error text for a too-short password, or null when it is fine. */
fun passwordProblem(p: String): String? = if (p.length < PASSWORD_MIN) "رمز عبور حداقل ۸ کاراکتر باشه" else null

/**
 * Small in-memory throttle for actions that talk to the server (sign-in, sign-up, reset codes, messages, …).
 * It is a first line of defence on the phone; the server enforces its own limits as well (migrations_011).
 */
object RateLimiter {
    private val hits = HashMap<String, ArrayDeque<Long>>()
    private val fails = HashMap<String, Int>()
    private val lockUntil = HashMap<String, Long>()

    /** 0 = allowed (and counted); otherwise the milliseconds to wait before the next try. */
    @Synchronized
    fun tryAcquire(key: String, max: Int, windowMs: Long, now: Long = System.currentTimeMillis()): Long {
        val locked = (lockUntil[key] ?: 0L) - now
        if (locked > 0) return locked
        val q = hits.getOrPut(key) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() >= windowMs) q.removeFirst()
        if (q.size >= max) return windowMs - (now - q.first())
        q.addLast(now)
        return 0L
    }

    /** After repeated failures (wrong password, wrong code) the key is locked for longer and longer: 30 s … 15 min. */
    @Synchronized
    fun recordFailure(key: String, freeTries: Int = 4, now: Long = System.currentTimeMillis()) {
        val n = (fails[key] ?: 0) + 1
        fails[key] = n
        if (n > freeTries) {
            val extra = (n - freeTries - 1).coerceAtMost(5)
            lockUntil[key] = now + (30_000L shl extra).coerceAtMost(15 * 60_000L)
        }
    }

    @Synchronized
    fun recordSuccess(key: String) {
        fails.remove(key)
        lockUntil.remove(key)
        hits.remove(key)
    }

    @Synchronized
    fun reset() { hits.clear(); fails.clear(); lockUntil.clear() }
}
