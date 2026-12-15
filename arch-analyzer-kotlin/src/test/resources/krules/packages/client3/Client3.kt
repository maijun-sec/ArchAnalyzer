package client3

import stable.Stable

/**
 * A package that depends on the stable one.
 */
class Client3 {

    fun use(stable: Stable): Int {
        return stable.one()
    }
}
