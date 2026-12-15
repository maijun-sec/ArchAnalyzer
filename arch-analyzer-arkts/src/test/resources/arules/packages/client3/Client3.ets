import { Stable } from '../stable/Stable';

/**
 * A package that depends on the stable one.
 */
export class Client3 {

    public use(stable: Stable): number {
        return stable.one();
    }
}
