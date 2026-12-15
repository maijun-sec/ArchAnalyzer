package unstable

import p1.One
import p2.Two

/**
 * The unstable package: it depends on two packages and one package depends
 * on it, so its instability is two divided by three.
 */
class Unstable {

    fun one(): Int {
        return One().one()
    }

    fun two(): Int {
        return Two().two()
    }
}
