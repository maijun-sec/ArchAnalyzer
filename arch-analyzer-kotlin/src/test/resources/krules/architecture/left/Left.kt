package left

import right.Right

/**
 * One half of a cycle.
 *
 * This package depends on the other one and the other one depends on
 * this one, so the package graph holds a cycle of two packages.
 */
class Left {

    private var counter: Int = 0

    fun use(right: Right): Int {
        this.counter = this.counter + 1
        return right.value(this.counter)
    }

    fun value(argument: Int): Int {
        return argument + this.counter
    }
}
