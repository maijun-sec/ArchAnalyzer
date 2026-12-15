package rules.packages.stable;

import rules.packages.unstable.Unstable;

/**
 * The stable package: it depends on the unstable one and three packages
 * depend on it, so its instability is one divided by four.
 */
public class Stable {

    public int one(Unstable unstable) {
        return unstable.one(null);
    }
}
