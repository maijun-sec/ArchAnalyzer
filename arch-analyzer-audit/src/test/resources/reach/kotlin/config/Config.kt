package config

/**
 * The config package of the reach program.
 */

/** The budget of the program: the other package reads it. */
val budget: Int = 10

/**
 * The settings of the program: the other package reads its state.
 */
class Settings {

    /** The rate that the other package reads. */
    var rate: Int = 0
}
