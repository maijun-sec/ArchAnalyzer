/**
 * The counter of the disagreeing sample.
 */
export class Counter {

    /** Counts one more. */
    bump() {
        return 1;
    }
}

/**
 * The other type that is handed to the parameter.
 */
export class Echo {

    /** Says something. */
    echo() {
        return 2;
    }
}
