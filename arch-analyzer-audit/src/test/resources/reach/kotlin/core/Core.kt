package core

import config.Settings
import config.budget

/**
 * The base of the hierarchy: it holds the state that the middle reads.
 */
open class Base {

    /** The state of the base. */
    protected val total: Int = 0

    /** Reads the state of the base. */
    open fun value(amount: Int): Int {
        return total + amount
    }
}

/**
 * The middle: it reads the state of its ancestor.
 */
class Middle : Base() {

    /** Reads the state of the ancestor. */
    fun use(amount: Int): Int {
        return super.total + amount
    }
}

/**
 * The first of the two twins: they write the same lines.
 */
class TwinOne : Base() {

    /** The body that the other twin writes as well. */
    fun same(amount: Int): Int {
        val left = amount + 1
        val right = amount + 2
        val sum = left + right
        val result = sum + amount
        return result
    }
}

/**
 * The second of the two twins.
 */
class TwinTwo : Base() {

    /** The body that the other twin writes as well. */
    fun same(amount: Int): Int {
        val left = amount + 1
        val right = amount + 2
        val sum = left + right
        val result = sum + amount
        return result
    }
}

/**
 * The registry: three types read its state.
 */
class Registry {

    /** The state that three types read. */
    var count: Int = 0

    /** Hands the registry over. */
    fun next(): Registry {
        return this
    }

    /** Reads the state of the registry. */
    fun read(): Int {
        return count
    }
}

/**
 * The first reader of the shared state.
 */
class ReaderOne {

    /** Reads the state of the registry. */
    fun read(registry: Registry, settings: Settings): Int {
        return registry.count
    }
}

/**
 * The second reader of the shared state.
 */
class ReaderTwo {

    /** Reads the state of the registry. */
    fun read(registry: Registry, settings: Settings): Int {
        return registry.count
    }
}

/**
 * The third reader of the shared state.
 */
class ReaderThree {

    /** Reads the state of the registry. */
    fun read(registry: Registry, settings: Settings): Int {
        return registry.count
    }
}

/**
 * The chain: a call made on the result of another call.
 */
class Chain {

    /** The chain of calls. */
    fun run(registry: Registry): Int {
        return registry.next().read()
    }
}

/**
 * The type with the static member.
 */
class Tally {

    /** The counter of the type. */
    companion object {
        /** The counter of the type. */
        var calls: Int = 0

        /** Counts one more. */
        fun count(amount: Int): Int {
            calls = calls + amount
            return calls
        }
    }
}

/**
 * The reader of the data of the other package.
 */
class Reader {

    /** Reads the rate of the settings and the budget of the other package. */
    fun read(settings: Settings): Int {
        return settings.rate + budget
    }
}

/**
 * A function at the scope of the module.
 */
fun helper(amount: Int): Int {
    return amount + 1
}
