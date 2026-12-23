/**
 * The money of the sample.
 */
export class Money {

    /** The amount. */
    constructor() {
        this.amount = 1;
    }
}

/**
 * The pair that the destructuring takes apart.
 */
export class Pair {

    /** The first value. */
    constructor() {
        this.first = new Money();
        this.second = new Money();
    }
}

/** The pair of the file scope. */
export const source = new Pair();

/** The names that the destructuring binds. */
const { first, second } = source;

/**
 * The type that reads the names that the destructuring binds.
 */
export class Reader {

    /** Reads the two names of the file scope. */
    read() {
        return first.amount + second.amount;
    }
}
