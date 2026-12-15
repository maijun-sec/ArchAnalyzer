package middleman

/**
 * A type that only forwards.
 *
 * Both members call exactly one method of another type and touch no data:
 * delegations = 2 and nom = 3. The criterion of the rule is nom >= 2 and
 * delegations >= nom - 1.
 */
class Forwarder {

    fun first(target: Target): Int {
        return target.one()
    }

    fun second(target: Target): Int {
        return target.two()
    }
}
