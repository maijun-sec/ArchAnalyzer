/**
 * A counter that hands its state out through an accessor.
 *
 * The getter and the setter carry the name of the property they serve, and
 * the property is the way the code reaches them.
 */
export class Counter {
    private value: number = 0;

    get size(): number {
        return this.value;
    }

    set size(next: number) {
        this.value = next;
    }

    /**
     * The size of the counter, read through the getter.
     */
    read(): number {
        return this.size;
    }

    /**
     * The size of the counter, written through the setter.
     */
    write(next: number): void {
        this.size = next;
    }
}
