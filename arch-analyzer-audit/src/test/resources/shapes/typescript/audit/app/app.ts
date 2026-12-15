/**
 * The application of the shapes program.
 */

import { Contract, Counter } from '../core/core';

/** The type that uses the other module. */
export class App {
    /** Calls into the counter and into the contract. */
    use(counter: Counter, contract: Contract): number {
        return counter.bump() + contract.contract();
    }
}