package constructors

/**
 * A class that declares no constructor at all.
 *
 * The compiler writes the constructor without parameters for it, and a call
 * of the class reaches that constructor.
 */
class Plain {

    /**
     * Does something.
     */
    fun work(): Int {
        return 1
    }
}

/**
 * A class that declares a primary constructor.
 */
class WithPrimary(val name: String)

/**
 * A class whose primary constructor has nothing but default values.
 *
 * The compiler writes a constructor without parameters for such a class as
 * well, but the call that leaves the defaults out reaches the constructor
 * that is written down.
 */
class WithDefaults(val name: String = "anonymous")

/**
 * A class that declares a secondary constructor.
 */
class WithSecondary {

    /**
     * The name of the class.
     */
    var name: String = ""

    /**
     * Builds the class with a name.
     */
    constructor(name: String) {
        this.name = name
    }
}

/**
 * An interface: it cannot be created, so it has no constructor.
 */
interface Service {

    /**
     * Runs the service.
     */
    fun run(): Int
}

/**
 * An object: it is the one instance of itself, so it has no constructor.
 */
object Registry {

    /**
     * The name of the registry.
     */
    val name: String = "registry"
}

/**
 * The user of the classes above.
 */
class User {

    /**
     * Builds everything and uses it.
     */
    fun build(): String {
        val plain = Plain()
        val primary = WithPrimary("primary")
        val defaults = WithDefaults()
        val secondary = WithSecondary("secondary")
        return plain.work() + primary.name + defaults.name + secondary.name
    }
}
