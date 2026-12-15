import { Right } from '../right/Right';

/**
 * One half of a cycle.
 *
 * This package depends on the other one and the other one depends on
 * this one, so the package graph holds a cycle of two packages.
 */
export class Left {

    private counter: number = 0;

    public use(right: Right): number {
        this.counter = this.counter + 1;
        return right.value(this.counter);
    }

    public value(argument: number): number {
        return argument + this.counter;
    }
}
