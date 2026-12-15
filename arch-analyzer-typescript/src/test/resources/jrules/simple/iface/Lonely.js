/**
 * A type that nobody uses.
 *
 * is_exported = 1, fanin = 0 and nom = 1. The criterion of the rule is
 * is_exported == 1 and fanin == 0 and nom >= 1.
 */
export class Lonely {

    one() {
        return 1;
    }
}
