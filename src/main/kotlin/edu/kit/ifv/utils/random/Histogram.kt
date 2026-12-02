package edu.kit.ifv.utils.random
import java.util.NavigableMap
import java.util.SortedMap
import java.util.TreeMap

/**
 * A histogram is a distribution of discrete values.
 *
 * @param T the generic type of the values in the histogram
 * @constructor Create a Histogram with the given name.
 *              Values can be given as value distribution, cumulative distribution or set (for a uniform distribution).
 *
 * @property name name of the [Distribution]
 * @param cumulativeDistribution sorted map of ascending cumulative probabilities per value of the distribution
 */
class Histogram<T>(override val name: String, cumulativeDistribution: SortedMap<Double, T>) : Distribution<T> {

    // NavigableMap for a binary search per draw
    private val cumulativeDistribution: NavigableMap<Double, T> = TreeMap(cumulativeDistribution)

    constructor(name: String, distribution: Map<T, Number>) : this(
        name,
        cumulativeDistribution(name, distribution),
    )

    constructor(name: String, values: Set<T>) : this(
        name,
        cumulativeUniformDistribution(name, values),
    )

    override fun drawValue(randomNum: Double): T = (
        cumulativeDistribution.higherEntry(randomNum) ?: cumulativeDistribution.lastEntry()
        ).value
}

/**
 * Verify the given collection is not empty.
 */
private fun <T> verifySize(name: String, values: Collection<T>) {
    require(values.isNotEmpty()) { "At least one element is required to create Histogram $name" }
}

/**
 * Compute the cumulative distribution for the given values + weights.
 *
 * If all weights are 0, apply uniform draw from set of values.
 *
 * @param name name of the Histogram
 * @param distribution a set of values and their non-negative weights
 * @return the cumulative probability distribution of the given values
 */
private fun <T> cumulativeDistribution(name: String, distribution: Map<T, Number>): SortedMap<Double, T> {
    verifySize(name, distribution.keys)
    require(distribution.values.all { it.toDouble() >= 0 }) {
        "Cannot create a Histogram for a distribution with negative weights: $distribution"
    }

    val sum = distribution.values.sumOf { it.toDouble() }

    // if all weights are 0, all values have equal probability
    if (sum == 0.0) return cumulativeUniformDistribution("$name (zero weight sum)", distribution.keys)

    // if any weight is infinite, remove finite weights, remaining have equal probability
    if (sum.isInfinite()) {
        val infiniteValues = distribution.filter { it.value.toDouble().isInfinite() }.keys
        return cumulativeUniformDistribution("$name (infinite weight sum)", infiniteValues)
    }

    var current = 0.0
    return sequence {
        distribution.map {
            val increment = it.value.toDouble() / sum

            if (increment > 0) {
                current += increment
                yield(current to it.key)
            }
        }
    }.toMap().toSortedMap()
}

/**
 * Create a uniform cumulative distribution for the given values.
 *
 * @param name name of the Histogram
 * @param values a set of values
 * @return the uniform cumulative probability distribution of the given values
 */
private fun <T> cumulativeUniformDistribution(name: String, values: Set<T>): SortedMap<Double, T> {
    verifySize(name, values)
    val share = 1.0 / values.size
    return values.mapIndexed { index, value -> (1 + index) * share to value }.toMap().toSortedMap()
}
