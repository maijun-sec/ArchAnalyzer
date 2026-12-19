package intensive

/**
 * The first of the three types whose operations the method of the other file calls.
 */
class First {

    fun one(): Int = 1

    fun two(): Int = 2

    fun three(): Int = 3

    fun four(): Int = 4
}

/**
 * The second of the three.
 */
class Second {

    fun one(): Int = 1

    fun two(): Int = 2

    fun three(): Int = 3

    fun four(): Int = 4
}

/**
 * The third of the three.
 */
class Third {

    fun one(): Int = 1

    fun two(): Int = 2

    fun three(): Int = 3

    fun four(): Int = 4
}

/**
 * A type with three operations only.
 */
class Sparse {

    fun one(): Int = 1

    fun two(): Int = 2

    fun three(): Int = 3
}
