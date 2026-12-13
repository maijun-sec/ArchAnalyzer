/**
 * A vault that keeps its secret behind a hash.
 *
 * A private field is the state of its class all the same, and the class
 * reads it and writes it as it reads any other field of its own.
 */
export class Vault {
    /** @type {number} */
    #secret;

    /**
     * @param {number} secret the secret of the vault
     */
    constructor(secret) {
        this.#secret = secret;
    }

    /** @returns {number} */
    reveal() {
        return this.#secret;
    }

    /**
     * @param {number} value the new secret of the vault
     */
    change(value) {
        this.#secret = value;
    }
}
