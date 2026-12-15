package rules.packages.client2;

import rules.packages.stable.Stable;

/**
 * A package that depends on the stable one.
 */
public class Client2 {

    public int use(Stable stable) {
        return stable.one(null);
    }
}
