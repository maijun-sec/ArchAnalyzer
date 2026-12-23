/**
 * The counter of the ambiguous sample.
 */
export class Counter {

    /** Counts one more. */
    bump() {
        return 1;
    }
}

/**
 * The other type that holds the same member.
 */
export class Echo {

    /** Counts one more as well. */
    bump() {
        return 2;
    }
}
