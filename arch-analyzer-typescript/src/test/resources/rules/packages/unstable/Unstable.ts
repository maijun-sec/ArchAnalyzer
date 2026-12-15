import { One } from '../p1/One';
import { Two } from '../p2/Two';

/**
 * The unstable package: it depends on two packages and one package depends
 * on it, so its instability is two divided by three.
 */
export class Unstable {

    public one(): number {
        return new One().one();
    }

    public two(): number {
        return new Two().two();
    }
}
