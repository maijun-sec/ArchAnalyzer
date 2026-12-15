/**
 * A type that holds data and nothing else.
 *
 * Three public attributes, four accessors and one ordinary member: noa = 3,
 * nom_acc = 4, nom_nonacc = 1 and wmc_sub = 1. The criterion of the rule is
 * noa >= 3 and nom_acc >= 2 and nom_nonacc <= 2 and wmc_sub <= 3.
 */
class DataCarrier {

    /** @type {number} */
    first = 1;

    /** @type {number} */
    second = 2;

    /** @type {number} */
    third = 3;

    get firstValue() {
        return this.first;
    }

    get secondValue() {
        return this.second;
    }

    get thirdValue() {
        return this.third;
    }

    get total() {
        return this.first + this.second + this.third;
    }

    describe() {
        return "carrier";
    }
}
