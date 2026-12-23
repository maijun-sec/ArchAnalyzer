import { Counter } from '../core/core.js';

/**
 * The type whose parameter nobody fills.
 */
export class App {

    /** Calls into the counter. */
    use(counter) {
        return counter.bump();
    }
}
