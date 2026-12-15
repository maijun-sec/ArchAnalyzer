import { Unstable } from '../unstable/Unstable';

/**
 * The stable package: it depends on the unstable one and three packages
 * depend on it, so its instability is one divided by four.
 */
export class Stable {

    private unstable: Unstable = new Unstable();

    public one(): number {
        return this.unstable.one();
    }
}
