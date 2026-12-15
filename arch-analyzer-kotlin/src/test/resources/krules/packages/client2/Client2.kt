package client2

import stable.Stable

/**
 * A package that depends on the stable one.
 */
class Client2 {

    fun use(stable: Stable): Int {
        return stable.one()
    }
}
