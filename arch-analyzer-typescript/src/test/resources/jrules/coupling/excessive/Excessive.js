
/**
 * The target number 1.
 */
class TargetOne {

    one() {
        return 1;
    }
}

/**
 * The target number 2.
 */
class TargetTwo {

    one() {
        return 2;
    }
}

/**
 * The target number 3.
 */
class TargetThree {

    one() {
        return 3;
    }
}

/**
 * The target number 4.
 */
class TargetFour {

    one() {
        return 4;
    }
}

/**
 * The target number 5.
 */
class TargetFive {

    one() {
        return 5;
    }
}

/**
 * The target number 6.
 */
class TargetSix {

    one() {
        return 6;
    }
}

/**
 * The target number 7.
 */
class TargetSeven {

    one() {
        return 7;
    }
}

/**
 * The target number 8.
 */
class TargetEight {

    one() {
        return 8;
    }
}

/**
 * The target number 9.
 */
class TargetNine {

    one() {
        return 9;
    }
}

/**
 * The target number 10.
 */
class TargetTen {

    one() {
        return 10;
    }
}

/**
 * The target number 11.
 */
class TargetEleven {

    one() {
        return 11;
    }
}

/**
 * The target number 12.
 */
class TargetTwelve {

    one() {
        return 12;
    }
}

/**
 * The target number 13.
 */
class TargetThirteen {

    one() {
        return 13;
    }
}

/**
 * The target number 14.
 */
class TargetFourteen {

    one() {
        return 14;
    }
}

/**
 * The target number 15.
 */
class TargetFifteen {

    one() {
        return 15;
    }
}

/**
 * The target number 16.
 */
class TargetSixteen {

    one() {
        return 16;
    }
}

/**
 * The target number 17.
 */
class TargetSeventeen {

    one() {
        return 17;
    }
}

/**
 * The target number 18.
 */
class TargetEighteen {

    one() {
        return 18;
    }
}

/**
 * The target number 19.
 */
class TargetNineteen {

    one() {
        return 19;
    }
}

/**
 * The target number 20.
 */
class TargetTwenty {

    one() {
        return 20;
    }
}

/**
 * The target number 21.
 */
class TargetTwentyOne {

    one() {
        return 21;
    }
}

/**
 * The excessively coupled class.
 *
 * It talks to twenty-one different types and owns no attribute of its own:
 * cbo = 22 and tcc = 0. The criterion of the rule is cbo > 20.
 */
class Excessive {

    /**
     * @param {TargetOne} target the type that is called
     * @returns {number} the answer of the type
     */
    toOne(target) {
        return target.one();
    }

    /**
     * @param {TargetTwo} target the type that is called
     * @returns {number} the answer of the type
     */
    toTwo(target) {
        return target.one();
    }

    /**
     * @param {TargetThree} target the type that is called
     * @returns {number} the answer of the type
     */
    toThree(target) {
        return target.one();
    }

    /**
     * @param {TargetFour} target the type that is called
     * @returns {number} the answer of the type
     */
    toFour(target) {
        return target.one();
    }

    /**
     * @param {TargetFive} target the type that is called
     * @returns {number} the answer of the type
     */
    toFive(target) {
        return target.one();
    }

    /**
     * @param {TargetSix} target the type that is called
     * @returns {number} the answer of the type
     */
    toSix(target) {
        return target.one();
    }

    /**
     * @param {TargetSeven} target the type that is called
     * @returns {number} the answer of the type
     */
    toSeven(target) {
        return target.one();
    }

    /**
     * @param {TargetEight} target the type that is called
     * @returns {number} the answer of the type
     */
    toEight(target) {
        return target.one();
    }

    /**
     * @param {TargetNine} target the type that is called
     * @returns {number} the answer of the type
     */
    toNine(target) {
        return target.one();
    }

    /**
     * @param {TargetTen} target the type that is called
     * @returns {number} the answer of the type
     */
    toTen(target) {
        return target.one();
    }

    /**
     * @param {TargetEleven} target the type that is called
     * @returns {number} the answer of the type
     */
    toEleven(target) {
        return target.one();
    }

    /**
     * @param {TargetTwelve} target the type that is called
     * @returns {number} the answer of the type
     */
    toTwelve(target) {
        return target.one();
    }

    /**
     * @param {TargetThirteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toThirteen(target) {
        return target.one();
    }

    /**
     * @param {TargetFourteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toFourteen(target) {
        return target.one();
    }

    /**
     * @param {TargetFifteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toFifteen(target) {
        return target.one();
    }

    /**
     * @param {TargetSixteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toSixteen(target) {
        return target.one();
    }

    /**
     * @param {TargetSeventeen} target the type that is called
     * @returns {number} the answer of the type
     */
    toSeventeen(target) {
        return target.one();
    }

    /**
     * @param {TargetEighteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toEighteen(target) {
        return target.one();
    }

    /**
     * @param {TargetNineteen} target the type that is called
     * @returns {number} the answer of the type
     */
    toNineteen(target) {
        return target.one();
    }

    /**
     * @param {TargetTwenty} target the type that is called
     * @returns {number} the answer of the type
     */
    toTwenty(target) {
        return target.one();
    }

    /**
     * @param {TargetTwentyOne} target the type that is called
     * @returns {number} the answer of the type
     */
    toTwentyOne(target) {
        return target.one();
    }
}

/**
 * The client that keeps the excessive class from being a speculative
 * generality: it calls seventeen of the twenty-one members, so that four of
 * them are left uncalled.
 */
class ExcessiveClient {

    use() {
        const excessive = new Excessive();
        let result = 0;
        result = result + excessive.toOne(new TargetOne());
        result = result + excessive.toTwo(new TargetTwo());
        result = result + excessive.toThree(new TargetThree());
        result = result + excessive.toFour(new TargetFour());
        result = result + excessive.toFive(new TargetFive());
        result = result + excessive.toSix(new TargetSix());
        result = result + excessive.toSeven(new TargetSeven());
        result = result + excessive.toEight(new TargetEight());
        result = result + excessive.toNine(new TargetNine());
        result = result + excessive.toTen(new TargetTen());
        result = result + excessive.toEleven(new TargetEleven());
        result = result + excessive.toTwelve(new TargetTwelve());
        result = result + excessive.toThirteen(new TargetThirteen());
        result = result + excessive.toFourteen(new TargetFourteen());
        result = result + excessive.toFifteen(new TargetFifteen());
        result = result + excessive.toSixteen(new TargetSixteen());
        result = result + excessive.toSeventeen(new TargetSeventeen());
        return result;
    }
}
