/**
 * A free function that is declared twice: once as a signature and once as
 * the body that carries it out.
 *
 * A function of a file is a member of its package, and an overload set is
 * one member there as well.
 */
export function render(value: string): string;
export function render(value: string): string {
    if (value.length === 0) {
        return 'empty';
    }
    return 'value: ' + value;
}
