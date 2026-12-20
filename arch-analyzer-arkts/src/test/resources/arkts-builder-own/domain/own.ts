/**
 * A function of the project that carries the name of a builder.
 *
 * The project wins over the framework: the call of the name is a call of
 * this function and not a call of the builder of the interface.
 */
export function Text(value: string): string {
    return value.toUpperCase();
}
