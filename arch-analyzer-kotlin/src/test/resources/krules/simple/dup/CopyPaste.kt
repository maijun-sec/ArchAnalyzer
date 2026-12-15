package dup

/**
 * Two members that write the same five lines.
 *
 * The block of five lines is written twice, so the duplication is ten lines
 * and the criterion of the rule is dup_lines >= 10.
 */
class CopyPaste {

    fun first(start: Int): Int {
        val one = start + 1
        val two = one + 1
        val three = two + 1
        val four = three + 1
        val five = four + 1
        return five
    }

    fun second(start: Int): Int {
        val one = start + 1
        val two = one + 1
        val three = two + 1
        val four = three + 1
        val five = four + 1
        return five
    }
}
