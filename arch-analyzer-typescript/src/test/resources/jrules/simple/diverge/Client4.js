import { DivergeTarget } from './DivergeTarget';

/**
 * A client that asks the diverging type for one thing.
 */
class Client4 {

    /**
     * @param {DivergeTarget} target the type that is asked
     * @returns {number} the answer of the type
     */
    ask(target) {
        return target.member4();
    }
}
