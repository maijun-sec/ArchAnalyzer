/**
 * The state of the package itself.
 */
export const localCounter = 0;

/**
 * The other state of the package, which one file of it reads under another
 * name.
 */
export const localTotal = 0;

/**
 * A reader of the state of its own package.
 *
 * The global variable it reads belongs to its own package, so the
 * dependency stays inside the package.
 */
export class Local {
    read(): number {
        return localCounter;
    }
}
