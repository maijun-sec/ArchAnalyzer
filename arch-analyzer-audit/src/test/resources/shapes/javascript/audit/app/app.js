/**
 * The application of the shapes program.
 */

import { Contract, Counter } from '../core/core.js';

/** The type that uses the other module. */
export class App {
    /** Calls into the counter and into the contract. */
    use(counter, contract) {
        return counter.bump() + contract.contract();
    }
}