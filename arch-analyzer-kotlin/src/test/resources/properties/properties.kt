package properties

/**
 * A class that holds its state in its body.
 *
 * The compiler writes a getter for every property of the body, the same way
 * it writes one for every component of a constructor.
 */
class WithBody {

    /**
     * The first property.
     */
    val first: String = "a"

    /**
     * The second property.
     */
    val second: String = "b"

    /**
     * The third property.
     */
    val third: String = "c"
}

/**
 * The same class, with its state in the constructor.
 */
class WithConstructor(val first: String, val second: String, val third: String)
