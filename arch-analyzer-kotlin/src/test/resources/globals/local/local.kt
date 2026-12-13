package local

/**
 * The name of the local environment.
 *
 * A top level property of the package local: a global variable of it.
 */
val localName: String = "local"

/**
 * A reader that reaches into the global of its own package.
 */
class LocalReader {

    /**
     * Reads the name.
     */
    fun read(): String {
        return localName
    }
}
