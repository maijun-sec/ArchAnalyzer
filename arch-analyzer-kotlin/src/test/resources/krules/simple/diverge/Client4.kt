package diverge

/**
 * A client that asks the diverging type for one thing.
 */
class Client4 {

    fun ask(target: DivergeTarget): Int {
        return target.member4()
    }
}
