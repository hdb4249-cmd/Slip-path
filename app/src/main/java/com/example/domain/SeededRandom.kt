package com.example.domain

/**
 * Deterministic 64-bit SplitMix64 PRNG.
 * Produces identical sequences across all Android API levels and JVM test hosts.
 */
class SeededRandom(seed: Long) {
    private var state: Long = if (seed == 0L) -0x61c8864680b583ebL else seed

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        return ((nextLong() ushr 1) % bound.toLong()).toInt()
    }

    fun nextBoolean(): Boolean = (nextLong() and 1L) == 0L

    fun <T> shuffle(list: MutableList<T>) {
        for (i in list.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
    }
}
