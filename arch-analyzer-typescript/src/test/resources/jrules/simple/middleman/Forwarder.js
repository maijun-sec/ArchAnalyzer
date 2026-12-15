import { Target } from './Target';

/**
 * A type that only forwards.
 *
 * Both members call exactly one method of another type and touch no data:
 * delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
 * delegations >= nom - 1.
 */
class Forwarder {

    /**
     * @param {Target} target the type that is called
     * @returns {number} the answer of the type
     */
    first(target) {
        return target.one();
    }

    /**
     * @param {Target} target the type that is called
     * @returns {number} the answer of the type
     */
    second(target) {
        return target.two();
    }
}
