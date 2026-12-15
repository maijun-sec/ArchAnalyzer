/**
 * A type that holds only static helpers.
 *
 * nom = 3, nstatic = 3 and noa = 0. The criterion of the rule is nom >= 3
 * and nstatic == nom and noa == 0.
 */
export class Helpers {

    public static one(): number {
        return 1;
    }

    public static two(): number {
        return 2;
    }

    public static three(): number {
        return 3;
    }
}
