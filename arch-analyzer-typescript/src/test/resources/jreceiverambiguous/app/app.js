import { Counter, Echo } from '../core/core.js';

/**
 * The type whose parameter two types of the file could hold.
 */
export class App {

    /** Calls into the counter. */
    use(counter) {
        return counter.bump();
    }
}
