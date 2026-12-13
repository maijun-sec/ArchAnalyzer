import { counter } from '../state/counter';

/**
 * A service of the shop that reads the global state of another package.
 */
export class Service {
    total(): number {
        return counter;
    }
}
