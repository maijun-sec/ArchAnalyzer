package reader

/**
 * A reader whose local variable hides the global of the same name.
 */
class Shadowed {

    /**
     * Reads the name of the environment, from the local variable.
     */
    fun read(): String {
        val environmentName = "shadowed"
        return environmentName
    }
}
