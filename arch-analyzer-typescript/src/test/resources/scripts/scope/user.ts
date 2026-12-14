/**
 * A script that uses the type of the other file without importing it.
 *
 * The name is resolved by the compiler, so the type of the other file is
 * found even though no import statement names it.
 */
function use(shared: Shared): number {
    return shared.read();
}
