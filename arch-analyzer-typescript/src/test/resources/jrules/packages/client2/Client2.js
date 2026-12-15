import { Stable } from '../stable/Stable';

/**
 * A package that depends on the stable one.
 */
class Client2 {

    /**
     * @param {Stable} stable the stable package
     * @returns {number} the value of the stable package
     */
    use(stable) {
        return stable.one();
    }
}
