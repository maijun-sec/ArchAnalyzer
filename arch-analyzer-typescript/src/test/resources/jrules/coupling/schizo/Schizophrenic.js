import { HelperOne, HelperTwo, HelperThree, HelperFour, HelperFive,
              HelperSix, HelperSeven, HelperEight, HelperNine, HelperTen,
              HelperEleven } from './Helpers';

/**
 * The schizophrenic class.
 *
 * It talks to eleven different types and owns no attribute of its own:
 * cbo = 12 and tcc = 0. Three client classes use it. The language has
 * neither an interface nor an abstract class, so there is no contract to
 * fulfil, and the criterion of the rule is
 * tcc < 0.2 and client_classes > 2.
 */
class Schizophrenic {

    /**
     * @param {HelperOne} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toOne(helper) {
        return helper.one();
    }

    /**
     * @param {HelperTwo} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toTwo(helper) {
        return helper.one();
    }

    /**
     * @param {HelperThree} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toThree(helper) {
        return helper.one();
    }

    /**
     * @param {HelperFour} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toFour(helper) {
        return helper.one();
    }

    /**
     * @param {HelperFive} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toFive(helper) {
        return helper.one();
    }

    /**
     * @param {HelperSix} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toSix(helper) {
        return helper.one();
    }

    /**
     * @param {HelperSeven} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toSeven(helper) {
        return helper.one();
    }

    /**
     * @param {HelperEight} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toEight(helper) {
        return helper.one();
    }

    /**
     * @param {HelperNine} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toNine(helper) {
        return helper.one();
    }

    /**
     * @param {HelperTen} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toTen(helper) {
        return helper.one();
    }

    /**
     * @param {HelperEleven} helper the helper that is called
     * @returns {number} the answer of the helper
     */
    toEleven(helper) {
        return helper.one();
    }
}

/**
 * The client that keeps the schizophrenic class from being a speculative
 * generality: it calls seven of the eleven members, so that four of them
 * are left uncalled.
 */
class SchizoClient {

    use() {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toOne(new HelperOne());
        result = result + schizophrenic.toTwo(new HelperTwo());
        result = result + schizophrenic.toThree(new HelperThree());
        result = result + schizophrenic.toFour(new HelperFour());
        result = result + schizophrenic.toFive(new HelperFive());
        result = result + schizophrenic.toSix(new HelperSix());
        result = result + schizophrenic.toSeven(new HelperSeven());
        return result;
    }
}

/**
 * The second client of the schizophrenic class: it calls the three members
 * that the first client leaves alone.
 */
class SchizoClientTwo {

    use() {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toEight(new HelperEight());
        result = result + schizophrenic.toNine(new HelperNine());
        result = result + schizophrenic.toTen(new HelperTen());
        return result;
    }
}

/**
 * The third client of the schizophrenic class: it calls the last member
 * that the first two clients leave alone.
 */
class SchizoClientThree {

    use() {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toEleven(new HelperEleven());
        return result;
    }
}
