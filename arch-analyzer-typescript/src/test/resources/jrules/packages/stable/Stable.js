import { Unstable } from '../unstable/Unstable';

/**
 * The stable package: it depends on the unstable one and three packages
 * depend on it, so its instability is one divided by four.
 */
export class Stable {

    /** @type {Unstable} */
    unstable = new Unstable();

    one() {
        return this.unstable.one();
    }
}
