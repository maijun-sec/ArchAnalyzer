package shop.hierarchy

/**
 * The root of a hierarchy that goes far deeper than it should.
 */
open class Level1

open class Level2 : Level1()

open class Level3 : Level2()

open class Level4 : Level3()

open class Level5 : Level4()

open class Level6 : Level5()

open class Level7 : Level6()

open class Level8 : Level7()

/**
 * The parent of a subclass that uses nothing of it.
 */
open class Base {
    val identifier: String = "base"

    fun describe(): String {
        return "base " + identifier
    }
}

/**
 * A subclass that uses neither the state nor the behaviour of its parent.
 */
class Refused : Base() {

    fun other(): String {
        return "other"
    }
}

/**
 * A subclass that only repeats what its parent says.
 */
class Repeater : Base() {

    override fun describe(): String {
        return "repeater"
    }
}
