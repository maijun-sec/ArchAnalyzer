/**
 * The money of the sample.
 */
export class Money {

    /** The amount. */
    public amount = 1;
}

/**
 * The pair that the destructuring takes apart.
 */
export class Pair {

    /** The first value. */
    public first = new Money();

    /** The second value. */
    public second = new Money();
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
    public read(): number {
        return first.amount + second.amount;
    }
}
