package rules.split.caller2;

import rules.split.center.Center;
import rules.split.center.CenterContract;

/**
 * The second of the five packages that use the schizophrenic module.
 *
 * The package depends on one package and no package depends on it, so its
 * instability is one: the criterion of the stable abstraction principle does not
 * hold.
 *
 * The member calls two members of the module, so it is no pure delegation
 * and the criterion of the middle man does not hold.
 */
public class CallerTwo {

    /** The member that uses the module. */
    public int apply(Center center, CenterContract contract) {
        return contract.contract() + center.size();
    }
}
