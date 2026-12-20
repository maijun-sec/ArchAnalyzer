package exposed

/**
 * A type that hands out every attribute it has and that has no
 * behaviour at all.
 *
 * Twelve public properties and no function: noa = npa = 12 and
 * nom_nonacc = 1, for the compiler writes the constructor of the class.
 * The criterion of the rule of the exposed state is noa == npa and
 * nom_nonacc <= 2 and npa >= 5.
 */
class Exposed {

    /** The alpha attribute. */
    val alpha: Int = 1

    /** The beta attribute. */
    val beta: Int = 2

    /** The gamma attribute. */
    val gamma: Int = 3

    /** The delta attribute. */
    val delta: Int = 4

    /** The epsilon attribute. */
    val epsilon: Int = 5

    /** The zeta attribute. */
    val zeta: Int = 6

    /** The eta attribute. */
    val eta: Int = 7

    /** The theta attribute. */
    val theta: Int = 8

    /** The iota attribute. */
    val iota: Int = 9

    /** The kappa attribute. */
    val kappa: Int = 10

    /** The lumen attribute. */
    val lumen: Int = 11

    /** The mu attribute. */
    val mu: Int = 12
}
