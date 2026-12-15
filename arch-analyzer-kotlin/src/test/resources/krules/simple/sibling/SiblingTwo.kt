package sibling

/**
 * The second of the two siblings: it writes the same lines.
 */
class SiblingTwo : Base() {

    fun compute(start: Int): Int {
        val one = start + 1
        val two = one + 1
        val three = two + 1
        val four = three + 1
        val five = four + 1
        val six = five + 1
        val seven = six + 1
        val eight = seven + 1
        val nine = eight + 1
        return nine
    }
}
