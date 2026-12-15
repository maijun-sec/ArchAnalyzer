package clump

/**
 * A type that carries the two groups, once each.
 *
 * The pair Name and Ratio travels together in three signatures and so does
 * the pair Name and Size, so there are two groups.
 */
class ClumpSourceThree {

    fun take(name: Name, ratio: Ratio) {
        val ignored = ratio
    }

    fun give(name: Name, size: Size) {
        val ignored = size
    }
}
