import { Left } from '../left/Left';

/**
 * The other half of the cycle.
 *
 * The two packages call each other, which is what a cycle of the
 * package graph is made of.
 */
export class Right {

    /** @type {number} */
    counter = 0;

    /**
     * @param {Left} left the other half of the cycle
     * @returns {number} the value of the other half
     */
    use(left) {
        this.counter = this.counter + 1;
        return left.value(this.counter);
    }

    /**
     * @param {number} argument the argument of the call
     * @returns {number} the value of the half
     */
    value(argument) {
        let result = argument;
        result = result + this.counter;
        return result;
    }
}
