package right

import left.Left

/**
 * The other half of the cycle.
 *
 * The two packages call each other, which is what a cycle of the
 * package graph is made of.
 */
class Right {

    private var counter: Int = 0

    fun use(left: Left): Int {
        this.counter = this.counter + 1
        return left.value(this.counter)
    }

    fun value(argument: Int): Int {
        var result = argument
        result = result + this.counter
        return result
    }
}
