import { Target } from './Target';

/**
 * A type that only forwards.
 *
 * Both members call exactly one method of another type and touch no data:
 * delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
 * delegations >= nom - 1.
 */
export class Forwarder {

    public first(target: Target): number {
        return target.one();
    }

    public second(target: Target): number {
        return target.two();
    }
}
