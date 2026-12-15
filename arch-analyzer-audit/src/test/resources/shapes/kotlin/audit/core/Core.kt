package audit.core

/** The counter of the module. */
var total: Int = 0

/** The base of the hierarchy: it is abstract and it holds the state. */
abstract class Base {

    /** The state of the base. */
    protected val seed: Int = 0

    /** Reads the state of the base: it is an accessor. */
    fun value(): Int {
        return seed
    }
}

/** The middle of the hierarchy: Kotlin writes a class as closed, so a class that is inherited is written open. */
open class Middle : Base() {

    /** Doubles the value of the base. */
    fun twice(): Int {
        return value() * 2
    }
}

/** The leaf of the hierarchy. */
class Leaf : Middle() {

    /** Quadruples the value of the base. */
    fun quad(): Int {
        return twice() * 2
    }
}

/** A contract. */
interface Contract {

    /** The operation of the contract. */
    fun contract(): Int
}

/** The type that keeps the contract. */
class ContractImpl : Contract {

    /** Keeps the contract. */
    override fun contract(): Int {
        return 7
    }
}

/** An enumeration. */
enum class Color {

    /** The first colour. */
    RED,
    /** The second colour. */
    GREEN,
    /** The third colour. */
    BLUE
}

/** The counter of the module. */
class Counter {

    /** Counts one more. */
    fun bump(): Int {
        total = total + 1
        return total
    }
}

/** The recursion. */
class Recur {

    /** The factorial: the member calls itself. */
    fun fact(n: Int): Int {
        if (n <= 1) {
            return 1
        }
        return n * fact(n - 1)
    }
}

/** The type with two members of the same body. */
class Twin {

    /** The first one. */
    fun one(): Int {
        val a = 1
        val b = 2
        val c = 3
        val d = 4
        val e = 5
        return a + b + c + d + e
    }

    /** The second one: the same body as the first one. */
    fun two(): Int {
        val a = 1
        val b = 2
        val c = 3
        val d = 4
        val e = 5
        return a + b + c + d + e
    }
}