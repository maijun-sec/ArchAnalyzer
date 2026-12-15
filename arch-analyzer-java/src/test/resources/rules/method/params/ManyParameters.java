package rules.method.params;

/**
 * A method with six parameters.
 *
 * nparam = 6, and the criterion of the rule is nparam > 5.
 */
public class ManyParameters {

    public int combine(int one, int two, int three, int four, int five, int six) {
        return one + two + three + four + five + six;
    }
}
