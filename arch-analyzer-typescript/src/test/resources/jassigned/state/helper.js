/**
 * The collaborator of the state of the shop.
 */
export class Helper {
    /** @type {number} */
    total;

    /**
     * @param {number} amount what is added
     * @returns {number} the total
     */
    add(amount) {
        this.total = this.total + amount;
        return this.total;
    }
}

/**
 * The other collaborator of the state of the shop.
 */
export class Other {
    /** @type {number} */
    total;

    /**
     * @param {number} amount what is added
     * @returns {number} the total
     */
    add(amount) {
        this.total = this.total + amount;
        return this.total;
    }
}
