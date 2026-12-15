package rules.packages.unstable;

import rules.packages.p1.One;
import rules.packages.p2.Two;

/**
 * The unstable package: it depends on two packages and nobody depends on
 * it, so its instability is one.
 */
public class Unstable {

    public int one(One one) {
        return one.one();
    }

    public int two(Two two) {
        return two.two();
    }
}
