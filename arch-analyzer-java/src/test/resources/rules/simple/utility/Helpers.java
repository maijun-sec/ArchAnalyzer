package rules.simple.utility;

/**
 * Three static members and no state at all.
 *
 * nom = 3, nstatic = 3 and noa = 0. The criterion of the rule is
 * nom >= 3 and nstatic == nom and noa == 0.
 */
public class Helpers {

    public static int add(int left, int right) {
        return left + right;
    }

    public static int subtract(int left, int right) {
        return left - right;
    }

    public static int multiply(int left, int right) {
        return left * right;
    }
}
