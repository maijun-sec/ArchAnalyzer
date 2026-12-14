/**
 * A type that the file hands out with an export statement at the bottom.
 *
 * The export modifier is nowhere near the declaration, so the statement
 * is the only place where the exposure shows.
 */
class Handed {
    /** @type {number} */
    total;

    /**
     * @param {number} amount what is added
     * @returns {number} the total
     */
    add(amount) {
        this.total += amount;
        return this.total;
    }
}

/**
 * A type that the file hands out as its default.
 */
class Defaulted {
    /** @type {string} */
    label;

    /**
     * @param {string} label the new label
     */
    setLabel(label) {
        this.label = label;
    }
}

/**
 * A type that the file keeps to itself.
 */
class Kept {
    /** @type {number} */
    value;
}

export { Handed };
export default Defaulted;
