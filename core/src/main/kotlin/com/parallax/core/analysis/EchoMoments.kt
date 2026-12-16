package com.parallax.core.analysis

/** A frame in one video that looks like a frame in another, found by comparing 64-bit frame hashes. */
data class EchoMatch(
    val videoId: Long,
    val timeMs: Long,
    val otherVideoId: Long,
    val otherTimeMs: Long,
    /** 1 means the hashes are identical; 0.9 means 6 of 64 bits differ. An estimate. */
    val similarity: Float,
)

data class HashedFrame(val videoId: Long, val timeMs: Long, val hash: Long, val luma: Float)

object EchoMoments {

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * For each sampled frame of [source], the most similar frame in [others] whose hash differs by at
     * most [maxDistance] bits. Flat frames (near black or white) are skipped because their hashes match
     * everything. Results are best first, at most [limit], and at least [spacingMs] apart in the source.
     */
    fun find(
        source: List<HashedFrame>,
        others: List<HashedFrame>,
        maxDistance: Int = 6,
        limit: Int = 30,
        spacingMs: Long = 3_000,
    ): List<EchoMatch> {
        val usable = { f: HashedFrame -> f.luma in 0.06f..0.94f && java.lang.Long.bitCount(f.hash) in 6..58 }
        val pool = others.filter(usable)
        val matches = source.filter(usable).mapNotNull { s ->
            var best: HashedFrame? = null; var bestD = Int.MAX_VALUE
            for (o in pool) {
                if (o.videoId == s.videoId) continue
                val d = hamming(s.hash, o.hash)
                if (d < bestD) { bestD = d; best = o }
            }
            best?.takeIf { bestD <= maxDistance }?.let { EchoMatch(s.videoId, s.timeMs, it.videoId, it.timeMs, 1f - bestD / 64f) }
        }.sortedByDescending { it.similarity }
        val picked = mutableListOf<EchoMatch>()
        for (m in matches) {
            if (picked.none { it.otherVideoId == m.otherVideoId && kotlin.math.abs(it.timeMs - m.timeMs) < spacingMs }) picked += m
            if (picked.size == limit) break
        }
        return picked
    }
}
