package loc

/**
 * A class that builds itself in an initialiser block.
 *
 * The block is the body of the constructor, and the constructor is not the
 * whole class: the method of the class is a member of its own.
 */
class WithInit {

    init {
        val name = "world"
    }

    /**
     * Greets somebody.
     */
    fun greet(): String {
        return "hello"
    }
}
