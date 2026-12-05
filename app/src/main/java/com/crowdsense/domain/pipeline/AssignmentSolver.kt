package com.crowdsense.domain.pipeline

import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin Hungarian algorithm (Kuhn-Munkres) for maximum-weight bipartite matching
 * on rectangular score matrices. Only edges with score >= minAcceptedScore are kept.
 */
internal object AssignmentSolver {

    /**
     * Given [scores] of shape `[numRows][numCols]`, returns a list of `(row, col)` pairs
     * maximizing total score such that each row and each column is used at most once,
     * and every matched pair has `scores[row][col] >= minAcceptedScore`.
     */
    fun maximizeAssignment(
        scores: Array<DoubleArray>,
        minAcceptedScore: Double
    ): List<Pair<Int, Int>> {
        val rows = scores.size
        if (rows == 0) return emptyList()
        val cols = scores[0].size
        if (cols == 0) return emptyList()

        // Pad to square matrix of size n = max(rows, cols) with 0-profit dummy edges
        // For edges below minAcceptedScore, assign profit 0.0 so dummy/unmatched is never worse.
        val n = max(rows, cols)
        val profit = Array(n) { r ->
            DoubleArray(n) { c ->
                if (r < rows && c < cols && scores[r][c] >= minAcceptedScore) {
                    scores[r][c]
                } else {
                    0.0
                }
            }
        }

        val maxProfit = profit.maxOfOrNull { row -> row.maxOrNull() ?: 0.0 } ?: 0.0
        if (maxProfit <= 0.0) return emptyList()

        // Convert maximization to minimization: cost = maxProfit - profit >= 0
        val cost = Array(n) { r ->
            DoubleArray(n) { c -> maxProfit - profit[r][c] }
        }

        // Standard O(n^3) 1-indexed Hungarian algorithm
        val u = DoubleArray(n + 1)
        val v = DoubleArray(n + 1)
        val p = IntArray(n + 1)
        val way = IntArray(n + 1)

        for (i in 1..n) {
            p[0] = i
            var j0 = 0
            val minv = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
            val used = BooleanArray(n + 1)
            do {
                used[j0] = true
                val i0 = p[j0]
                var delta = Double.POSITIVE_INFINITY
                var j1 = 0
                for (j in 1..n) {
                    if (!used[j]) {
                        val cur = cost[i0 - 1][j - 1] - u[i0] - v[j]
                        if (cur < minv[j]) {
                            minv[j] = cur
                            way[j] = j0
                        }
                        if (minv[j] < delta) {
                            delta = minv[j]
                            j1 = j
                        }
                    }
                }
                for (j in 0..n) {
                    if (used[j]) {
                        u[p[j]] += delta
                        v[j] -= delta
                    } else {
                        minv[j] -= delta
                    }
                }
                j0 = j1
            } while (p[j0] != 0)

            do {
                val j1 = way[j0]
                p[j0] = p[j1]
                j0 = j1
            } while (j0 != 0)
        }

        val result = mutableListOf<Pair<Int, Int>>()
        for (j in 1..n) {
            val r = p[j] - 1
            val c = j - 1
            if (r in 0 until rows && c in 0 until cols && scores[r][c] >= minAcceptedScore) {
                result.add(r to c)
            }
        }
        return result
    }

    /**
     * Computes Pearson correlation of two RSSI tracks resampled onto a 1-second grid.
     * Requires at least [minSamples] aligned samples spanning at least [minSpanMs].
     * Returns null if alignment requirements are not met.
     */
    fun pearsonOnOneSecondGrid(
        samplesA: List<Pair<Long, Double>>,
        samplesB: List<Pair<Long, Double>>,
        minSamples: Int = 10,
        minSpanMs: Long = 30_000L
    ): Double? {
        if (samplesA.isEmpty() || samplesB.isEmpty()) return null

        val gridA = toOneSecondGrid(samplesA)
        val gridB = toOneSecondGrid(samplesB)

        val commonSeconds = gridA.keys.intersect(gridB.keys).sorted()
        if (commonSeconds.size < minSamples) return null

        val spanMs = (commonSeconds.last() - commonSeconds.first()) * 1000L
        if (spanMs < minSpanMs) return null

        val xs = commonSeconds.map { gridA[it]!! }
        val ys = commonSeconds.map { gridB[it]!! }

        val meanX = xs.average()
        val meanY = ys.average()

        var num = 0.0
        var denX = 0.0
        var denY = 0.0
        for (i in xs.indices) {
            val dx = xs[i] - meanX
            val dy = ys[i] - meanY
            num += dx * dy
            denX += dx * dx
            denY += dy * dy
        }

        val denom = kotlin.math.sqrt(denX * denY)
        if (denom < 1e-6) {
            // Flat identical curves (e.g. stationary co-located): check proximity
            val meanDiff = kotlin.math.abs(meanX - meanY)
            return if (meanDiff <= 3.0) 0.5 else 0.0
        }
        return (num / denom).coerceIn(-1.0, 1.0)
    }

    private fun toOneSecondGrid(samples: List<Pair<Long, Double>>): Map<Long, Double> {
        // Bucket to 1s intervals, with linear interpolation across short gaps <= 3s
        val direct = mutableMapOf<Long, MutableList<Double>>()
        for ((ts, rssi) in samples) {
            val sec = ts / 1000L
            direct.getOrPut(sec) { mutableListOf() }.add(rssi)
        }
        val averaged = direct.mapValues { (_, list) -> list.average() }.toSortedMap()
        if (averaged.size < 2) return averaged

        val interpolated = averaged.toMutableMap()
        val keys = averaged.keys.toList()
        for (i in 0 until keys.size - 1) {
            val s0 = keys[i]
            val s1 = keys[i + 1]
            val gap = s1 - s0
            if (gap in 2L..3L) {
                val v0 = averaged[s0]!!
                val v1 = averaged[s1]!!
                for (step in 1L until gap) {
                    val frac = step.toDouble() / gap.toDouble()
                    interpolated[s0 + step] = v0 + frac * (v1 - v0)
                }
            }
        }
        return interpolated
    }

    fun overlapSightingCounts(
        timesA: List<Long>,
        timesB: List<Long>,
        minOverlapMs: Long = 5_000L
    ): Triple<Long, Int, Int> {
        if (timesA.isEmpty() || timesB.isEmpty()) return Triple(0L, 0, 0)
        val start = max(timesA.first(), timesB.first())
        val end = min(timesA.last(), timesB.last())
        val overlap = end - start
        if (overlap <= minOverlapMs) return Triple(overlap.coerceAtLeast(0L), 0, 0)
        val countA = timesA.count { it in start..end }
        val countB = timesB.count { it in start..end }
        return Triple(overlap, countA, countB)
    }
}
