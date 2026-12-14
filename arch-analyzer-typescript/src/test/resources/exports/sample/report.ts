/**
 * A type that the file hands out with an export statement at the bottom.
 *
 * The export modifier is nowhere near the declaration, so the statement
 * is the only place where the exposure shows.
 */
class Handed {
    private total = 0;

    /**
     * @param amount what is added
     * @returns the total
     */
    add(amount: number): number {
        this.total += amount;
        return this.total;
    }
}

/**
 * A type that the file hands out as its default.
 */
class Defaulted {
    private label = '';

    /**
     * @param label the new label
     */
    setLabel(label: string): void {
        this.label = label;
    }
}

/**
 * A type that the file keeps to itself.
 */
class Kept {
    private value = 0;
}

export { Handed };
export default Defaulted;
