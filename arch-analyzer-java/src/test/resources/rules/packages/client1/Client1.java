package rules.packages.client1;

import rules.packages.stable.Stable;

/**
 * A package that depends on the stable one.
 */
public class Client1 {

    public int use(Stable stable) {
        return stable.one(null);
    }
}
