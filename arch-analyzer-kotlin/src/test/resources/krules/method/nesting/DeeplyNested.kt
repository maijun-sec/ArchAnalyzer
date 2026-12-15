package nesting

/**
 * A method with four levels of nesting.
 *
 * max_nesting = 4, and the criterion of the rule is max_nesting >= 4.
 */
class DeeplyNested {

    fun nested(value: Int): Int {
        if (value > 0) {
            if (value > 1) {
                if (value > 2) {
                    if (value > 3) {
                        return 4
                    }
                }
            }
        }
        return 0
    }
}
