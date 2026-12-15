import { One } from '../p1/One';
import { Two } from '../p2/Two';

/**
 * The unstable package: it depends on two packages and one package depends
 * on it, so its instability is two divided by three.
 */
export class Unstable {

    one() {
        return new One().one();
    }

    two() {
        return new Two().two();
    }
}
