package app

import core.Counter
import core.Helper

/**
 * The first of the three readers: they take the same pair of parameters.
 */
class ReaderOne {

    /** Reads the state of the helper of the other package. */
    fun read(helper: Helper, counter: Counter): Int {
        return helper.one + helper.two + helper.three
    }
}

/**
 * The second of the three readers.
 */
class ReaderTwo {

    /** Reads the state of the helper of the other package. */
    fun read(helper: Helper, counter: Counter): Int {
        return helper.one + helper.two + helper.three
    }
}

/**
 * The third of the three readers.
 */
class ReaderThree {

    /** Reads the state of the helper of the other package. */
    fun read(helper: Helper, counter: Counter): Int {
        return helper.one + helper.two + helper.three
    }
}

/**
 * The caller that fills the parameters of the readers.
 */
class Caller {

    /** Calls the three readers with a helper and with a counter. */
    fun call(): Int {
        val helper = Helper()
        val counter = Counter()
        val one = ReaderOne()
        val two = ReaderTwo()
        val three = ReaderThree()
        return one.read(helper, counter)
                + two.read(helper, counter)
                + three.read(helper, counter)
    }
}
