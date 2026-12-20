/**
 * A type that hands out every attribute it has and that has no
 * behaviour at all.
 *
 * Twelve public attributes and no method: noa = npa = 12 and nom = 0.
 * The criterion of the rule of the exposed state is noa == npa and
 * nom <= 2 and npa >= 10.
 */
export class Exposed {

    /** The alpha attribute. */
    public alpha: number = 1;

    /** The beta attribute. */
    public beta: number = 2;

    /** The gamma attribute. */
    public gamma: number = 3;

    /** The delta attribute. */
    public delta: number = 4;

    /** The epsilon attribute. */
    public epsilon: number = 5;

    /** The zeta attribute. */
    public zeta: number = 6;

    /** The eta attribute. */
    public eta: number = 7;

    /** The theta attribute. */
    public theta: number = 8;

    /** The iota attribute. */
    public iota: number = 9;

    /** The kappa attribute. */
    public kappa: number = 10;

    /** The lumen attribute. */
    public lumen: number = 11;

    /** The mu attribute. */
    public mu: number = 12;
}
