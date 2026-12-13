package reader

import settings.environmentName

/**
 * A reader that reaches into the global of another package.
 */
class Reader {

    /**
     * Reads the name of the environment.
     */
    fun read(): String {
        return environmentName
    }
}
