package stable

import unstable.Unstable

/**
 * The stable package: it depends on the unstable one and three packages
 * depend on it, so its instability is one divided by four.
 */
class Stable {

    private val unstable: Unstable = Unstable()

    fun one(): Int {
        return this.unstable.one()
    }
}
