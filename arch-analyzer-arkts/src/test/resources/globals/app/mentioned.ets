/**
 * A reader that mentions the name of the global without reading it.
 *
 * The name stands in a comment and in a string, and neither of them is a
 * read of the variable.
 */
export class Mentioned {
    label(): string {
        // the counter of the shop
        return 'counter';
    }
}
