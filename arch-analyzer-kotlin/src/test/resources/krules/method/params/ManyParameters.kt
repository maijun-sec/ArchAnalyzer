package params

/**
 * A method with six parameters.
 *
 * nparam = 6, and the criterion of the rule is nparam > 4.
 */
class ManyParameters {

    fun combine(one: Int, two: Int, three: Int,
                four: Int, five: Int, six: Int): Int {
        return one + two + three + four + five + six
    }
}
