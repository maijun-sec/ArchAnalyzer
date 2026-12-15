package speculative

/**
 * A type with members that nobody calls.
 *
 * nom = 9 and unused_members = 8. The criterion of the rule is nom >= 8 and
 * unused_members >= 5.
 */
class Speculative {

    fun member1(): Int {
        return 1
    }

    fun member2(): Int {
        return 2
    }

    fun member3(): Int {
        return 3
    }

    fun member4(): Int {
        return 4
    }

    fun member5(): Int {
        return 5
    }

    fun member6(): Int {
        return 6
    }

    fun member7(): Int {
        return 7
    }

    fun member8(): Int {
        return 8
    }
}
