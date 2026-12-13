package accessors

import settings.environmentName

/**
 * A class whose accessor reads the global of another package.
 *
 * The accessor of a property is a member of the class, so the read of the
 * global belongs to the class.
 */
class WithGetter {

    /**
     * The name of the environment.
     */
    val name: String
        get() = environmentName
}
