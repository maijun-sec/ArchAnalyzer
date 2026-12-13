import { sharedCounter } from '../state/counters';

/**
 * A reader of the state of another package.
 *
 * The state it reads belongs to no type, so the dependency it holds on the
 * other package is not stated by any signature.
 */
export class Reader {
    /**
     * Reads the global variable of the other package.
     */
    read(): number {
        return sharedCounter;
    }

    /**
     * The local variable hides the global one, so the body reaches no
     * global at all.
     */
    shadowed(): number {
        const sharedCounter = 5;
        return sharedCounter;
    }
}

/**
 * A function of the file that reads the global variable of the other
 * package as well.
 */
export function readShared(): number {
    return sharedCounter;
}
