package rules.packages.client3;

import rules.packages.stable.Stable;

/**
 * A package that depends on the stable one.
 */
public class Client3 {

    public int use(Stable stable) {
        return stable.one(null);
    }
}
