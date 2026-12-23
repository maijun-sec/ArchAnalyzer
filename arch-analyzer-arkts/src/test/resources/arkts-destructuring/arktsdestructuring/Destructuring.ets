/**
 * The money of the sample.
 */
export class Money {

    /** The amount. */
    amount: number = 1;
}

/**
 * The pair that the destructuring takes apart.
 */
export class Pair {

    /** The first value. */
    first: Money = new Money();

    /** The second value. */
    second: Money = new Money();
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
    read(): number {
        return first.amount + second.amount;
    }
}
