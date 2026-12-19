/**
 * The config package of the reach program.
 */

/** The budget of the program: the other package reads it. */
export const budget = 10;

/** The settings of the program: the other package reads its state. */
export class Settings {
    /** The rate that the other package reads. */
    rate: number = 0;
}

/** The third twin: the two packages write the same lines. */
export class TwinThree {
    /** The body that the other twin writes as well. */
    same(amount: number): number {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        return total;
    }
}
