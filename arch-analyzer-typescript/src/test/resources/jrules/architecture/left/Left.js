import { Right } from '../right/Right';

/**
 * One half of a cycle.
 *
 * This package depends on the other one and the other one depends on
 * this one, so the package graph holds a cycle of two packages.
 */
export class Left {

    /** @type {number} */
    counter = 0;

    /**
     * @param {Right} right the other half of the cycle
     * @returns {number} the value of the other half
     */
    use(right) {
        this.counter = this.counter + 1;
        return right.value(this.counter);
    }

    /**
     * @param {number} argument the argument of the call
     * @returns {number} the value of the half
     */
    value(argument) {
        return argument + this.counter;
    }
}
