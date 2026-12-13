/**
 * A reader that keeps the name of the global for itself.
 *
 * The local variable shadows the global of the other package, so the reader
 * does not read it.
 */
export class Shadowed {
    total(): number {
        const counter = 1;
        return counter;
    }
}
