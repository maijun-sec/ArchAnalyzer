/**
 * The fourth of the five packages the schizophrenic module uses.
 *
 * The package holds one type and JavaScript has no abstraction at all, so its
 * abstraction is zero; it depends on no package and one package depends on it, so
 * its instability is zero: the criterion of the stable abstraction principle holds
 * and the rule fires.
 */
export class CalleeFour {

    /** The member the module calls. */
    figure() {
        return 1;
    }
}
