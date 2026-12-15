package refused

/**
 * The parent that carries state.
 */
open class RichParent {

    /** The state that the child never touches. */
    protected val secret: Int = 1

    open fun work() {
    }
}
