package diverge

/**
 * A client that asks the diverging type for one thing.
 */
class Client3 {

    fun ask(target: DivergeTarget): Int {
        return target.member3()
    }
}
