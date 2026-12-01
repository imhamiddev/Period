package dev.imhamid.period.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RateLimiterTest {
    @Before fun clean() = RateLimiter.reset()

    @Test fun blocksAfterMaxInWindow() {
        repeat(3) { assertEquals(0L, RateLimiter.tryAcquire("a", 3, 1000, now = 100L + it)) }
        assertTrue(RateLimiter.tryAcquire("a", 3, 1000, now = 500L) > 0)
        assertEquals(0L, RateLimiter.tryAcquire("a", 3, 1000, now = 1200L))
    }

    @Test fun keysAreIndependent() {
        assertEquals(0L, RateLimiter.tryAcquire("x", 1, 1000, now = 0L))
        assertEquals(0L, RateLimiter.tryAcquire("y", 1, 1000, now = 0L))
    }

    @Test fun repeatedFailuresLockTheKey() {
        repeat(4) { RateLimiter.recordFailure("u", freeTries = 4, now = 0L) }
        assertEquals(0L, RateLimiter.tryAcquire("u", 10, 1000, now = 1L))
        RateLimiter.recordFailure("u", freeTries = 4, now = 10L)
        assertTrue(RateLimiter.tryAcquire("u", 10, 1000, now = 20L) > 0)
        RateLimiter.recordSuccess("u")
        assertEquals(0L, RateLimiter.tryAcquire("u", 10, 1000, now = 30L))
    }

    @Test fun passwordNeedsEightCharacters() {
        assertNotNull(passwordProblem("1234567"))
        assertNull(passwordProblem("12345678"))
    }
}
