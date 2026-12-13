/**
 * The limit of the shop.
 *
 * The limit stands at file scope of this package, so it is a global variable
 * of the own package of the reader.
 */
export const limit = 5;

/**
 * A reader of the global state of its own package.
 */
export class Local {
    total(): number {
        return limit;
    }
}
