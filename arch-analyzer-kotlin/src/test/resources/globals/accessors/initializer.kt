package accessors

import settings.environmentName

/**
 * A class whose initialiser block reads the global of another package.
 *
 * The body of a constructor is the initialiser blocks of the class.
 */
class WithInit {

    /**
     * Reads the global when the object is built.
     */
    init {
        val name = environmentName
    }
}
