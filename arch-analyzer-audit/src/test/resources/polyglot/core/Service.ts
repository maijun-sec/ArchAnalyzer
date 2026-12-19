/**
 * The TypeScript side of the system that spans two languages.
 *
 * The class carries the same name as the Java side of the pair, so that a
 * run that covers both languages has to give every language a namespace of
 * its own.
 */
export class Service {
    private counter: number;

    constructor() {
        this.counter = 0;
    }

    run(first: number, second: number): number {
        if (first > 0) {
            return first + second;
        }
        this.counter = this.counter + 1;
        return this.counter;
    }
}
