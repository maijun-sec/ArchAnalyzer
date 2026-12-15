package core

import java.util.List

/**
 * The type with the accessor: it reads its own state and nothing else.
 */
class Holder {

    /** The state of the type. */
    val value: Int = 0
}

/**
 * The base of the hierarchy: the type that derives from it overrides its member.
 */
open class Base {

    /** Describes the type. */
    open fun describe(): String {
        return "base"
    }
}

/**
 * The type that overrides the member of its base.
 */
class Derived : Base() {

    /** Describes the type. */
    override fun describe(): String {
        return "derived"
    }
}

/**
 * The type that holds the data that the other package reads.
 */
class Helper {

    /** The first attribute that the readers read. */
    val one: Int = 1

    /** The second attribute that the readers read. */
    val two: Int = 2

    /** The third attribute that the readers read. */
    val three: Int = 3
}

/**
 * The second type of the pair of parameters that travel together.
 */
class Counter {

    /** The state of the counter. */
    val count: Int = 0
}

/**
 * The type that is abstract in the language that has abstract classes.
 */
class Sketch {

    /** The state of the sketch. */
    val mark: Int = 0
}

/**
 * The type that is an alias in the language that has type aliases.
 */
class Alias {

    /** The state of the alias. */
    val value: Int = 0
}
