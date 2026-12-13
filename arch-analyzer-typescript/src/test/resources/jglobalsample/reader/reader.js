import { sharedCounter } from '../state/counters';

/**
 * A reader of the state of another package.
 */
export class Reader {
    /**
     * Reads the global variable of the other package.
     */
    read() {
        return sharedCounter;
    }

    /**
     * The local variable hides the global one, so the body reaches no
     * global at all.
     */
    shadowed() {
        const sharedCounter = 5;
        return sharedCounter;
    }
}

/**
 * A function of the file that reads the global variable of the other
 * package as well.
 */
export function readShared() {
    return sharedCounter;
}
