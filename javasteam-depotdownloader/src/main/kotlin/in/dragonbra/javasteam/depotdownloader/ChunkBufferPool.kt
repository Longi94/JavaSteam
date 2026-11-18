package `in`.dragonbra.javasteam.depotdownloader

/**
 * Reuses the byte arrays a chunk passes through (downloaded, then decompressed), so a download
 * does not allocate two fresh arrays for every chunk.
 *
 * Arrays come in a few fixed sizes: powers of two from [MIN_BUFFER_SIZE] up to 1 MiB, and
 * [BUFFER_SIZE] on top. A request gets the smallest size that fits it, so a chunk waiting between
 * pipeline stages holds memory in proportion to its own size (at most about twice of it), not a
 * full-size array. A rented array is usually longer than the data in it: callers must carry the
 * length of the data themselves and never use the array's size.
 *
 * A rented array that is never given back is harmless, it is simply garbage collected. An array
 * must not be given back twice, or while anything still reads or writes it.
 *
 * @param maxIdle The idle budget, counted in arrays of [BUFFER_SIZE]: arrays kept while not in use
 * never add up to more than `maxIdle * BUFFER_SIZE` bytes. Beyond that an array given back replaces
 * idle arrays of sizes that are less in demand, or is dropped.
 */
internal class ChunkBufferPool(maxIdle: Int) {

    companion object {
        /**
         * The largest pooled size. Depot chunks are at most 1 MiB uncompressed. The slack is for a
         * chunk that does not compress: its downloaded form is slightly longer than its content
         * (container header and footer, the IV and the cipher padding).
         */
        const val BUFFER_SIZE: Int = (1024 + 64) * 1024

        /** The smallest pooled size. Smaller requests are rounded up to it. */
        const val MIN_BUFFER_SIZE: Int = 4 * 1024

        private const val MIN_SHIFT: Int = 12 // log2(MIN_BUFFER_SIZE)
        private const val MAX_POWER_OF_TWO: Int = 1024 * 1024

        // 4 KiB, 8 KiB, ..., 1 MiB, then BUFFER_SIZE.
        private val SIZES: IntArray = run {
            val powers = generateSequence(MIN_BUFFER_SIZE) { it * 2 }.takeWhile { it <= MAX_POWER_OF_TWO }.toList()
            (powers + BUFFER_SIZE).toIntArray()
        }

        /** Index into [SIZES] of the smallest size that holds [minSize]. [minSize] must not exceed [BUFFER_SIZE]. */
        private fun sizeIndex(minSize: Int): Int = when {
            minSize <= MIN_BUFFER_SIZE -> 0

            minSize > MAX_POWER_OF_TWO -> SIZES.lastIndex

            // Rounds up to the next power of two.
            else -> 32 - Integer.numberOfLeadingZeros(minSize - 1) - MIN_SHIFT
        }
    }

    private val maxIdleBytes: Long = maxIdle.coerceAtLeast(0).toLong() * BUFFER_SIZE

    // One stack of idle arrays per entry of SIZES. Guarded by [lock], like the two counters.
    private val idle = Array(SIZES.size) { ArrayDeque<ByteArray>() }

    private val lock = Any()

    private var idleBytes = 0L

    private var idleArrays = 0

    // When each size was last rented, as a value of [rentCount]. Decides which idle arrays make
    // room for others, see [giveBack].
    private val lastRented = LongArray(SIZES.size)

    private var rentCount = 0L

    /** Number of arrays currently kept for reuse. */
    val idleCount: Int get() = synchronized(lock) { idleArrays }

    /**
     * Returns an array of at least [minSize] bytes. Its contents are whatever its last user left in it.
     * A request above [BUFFER_SIZE] gets an array of its own, which is not kept when given back.
     */
    fun rent(minSize: Int): ByteArray {
        if (minSize > BUFFER_SIZE) {
            return ByteArray(minSize)
        }

        val index = sizeIndex(minSize)

        val reused = synchronized(lock) {
            lastRented[index] = ++rentCount

            idle[index].removeLastOrNull()?.also {
                idleBytes -= it.size
                idleArrays--
            }
        }

        return reused ?: ByteArray(SIZES[index])
    }

    /**
     * Hands [array] back for reuse. The caller must not touch it afterwards.
     *
     * When the idle budget is full, idle arrays of sizes that were rented less recently than this
     * one are dropped to make room. Without that, arrays of sizes nobody asks for anymore (the
     * small chunks at the start of a depot, say) would hold the budget for good and every other
     * size would be allocated fresh on each rent.
     */
    fun giveBack(array: ByteArray) {
        val index = SIZES.indexOf(array.size)
        if (index < 0 || array.size > maxIdleBytes) {
            return
        }

        synchronized(lock) {
            while (idleBytes + array.size > maxIdleBytes) {
                if (!dropStalestIdleArray(index)) {
                    return
                }
            }

            idle[index].addLast(array)
            idleBytes += array.size
            idleArrays++
        }
    }

    /**
     * Drops one idle array of the size that was rented longest ago, looking only at sizes rented
     * less recently than the size at [index]. Returns false if there is none. Call with [lock] held.
     */
    private fun dropStalestIdleArray(index: Int): Boolean {
        var stalest = -1

        for (other in idle.indices) {
            if (idle[other].isEmpty() || lastRented[other] >= lastRented[index]) continue
            if (stalest < 0 || lastRented[other] < lastRented[stalest]) stalest = other
        }

        if (stalest < 0) {
            return false
        }

        idleBytes -= idle[stalest].removeFirst().size
        idleArrays--
        return true
    }

    /** Drops every idle array. */
    fun clear() {
        synchronized(lock) {
            idle.forEach { it.clear() }
            idleBytes = 0L
            idleArrays = 0
        }
    }
}
