/**
 * The helper of the inference sample.
 */
export class Helper {
    /** The state that the reader reads. */
    total = 0;

    /** Adds to the state. */
    add(amount) {
        this.total = this.total + amount;
        return this.total;
    }
}
