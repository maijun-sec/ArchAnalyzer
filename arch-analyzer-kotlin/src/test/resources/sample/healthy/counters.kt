package healthy.counters

/**
 * A counter of things.
 *
 * The class carries one piece of state and two operations on it. It is small,
 * it is cohesive and nothing about it smells.
 */
class Counter(private var count: Int) {

    /**
     * Counts one thing more.
     */
    fun increment(): Int {
        count = count + 1
        return count
    }

    /**
     * The number of things that were counted.
     */
    fun value(): Int {
        return count
    }
}

/**
 * A pair of counters.
 */
class Counters(val first: Counter, val second: Counter) {

    /**
     * The sum of the two counters.
     */
    fun total(): Int {
        return first.value() + second.value()
    }
}
