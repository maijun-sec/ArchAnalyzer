import { Left } from '../left/Left';

/**
 * The other half of the cycle.
 *
 * The two packages call each other, which is what a cycle of the
 * package graph is made of.
 */
export class Right {

    private counter: number = 0;

    public use(left: Left): number {
        this.counter = this.counter + 1;
        return left.value(this.counter);
    }

    public value(argument: number): number {
        let result = argument;
        result = result + this.counter;
        return result;
    }
}
