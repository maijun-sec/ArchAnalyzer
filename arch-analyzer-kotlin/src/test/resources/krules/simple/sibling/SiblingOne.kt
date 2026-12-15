package sibling

/**
 * The first of the two siblings.
 *
 * The body below is written twice, once in each sibling: the duplication
 * between the siblings is at least ten lines, so the criterion of the rule
 * is dup_lines_sibling >= 10.
 */
class SiblingOne : Base() {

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
