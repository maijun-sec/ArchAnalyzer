package config

/**
 * The config package of the reach program.
 */

/** The budget of the program: the other package reads it. */
val budget: Int = 10

/**
 * The settings of the program: the other package reads its state.
 */
class Settings {

    /** The rate that the other package reads. */
    var rate: Int = 0
}

/**
 * The third twin: the two packages write the same lines.
 */
class TwinThree {

    /** The body that the other twin writes as well. */
    fun same(amount: Int): Int {
        val left = amount + 1
        val right = amount + 2
        val sum = left + right
        val result = sum + amount
        return result
    }
}
