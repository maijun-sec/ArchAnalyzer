package client1

import stable.Stable

/**
 * A package that depends on the stable one.
 */
class Client1 {

    fun use(stable: Stable): Int {
        return stable.one()
    }
}
