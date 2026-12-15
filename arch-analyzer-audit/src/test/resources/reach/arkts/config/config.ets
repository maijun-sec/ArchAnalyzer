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
