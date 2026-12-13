/**
 * A vault that keeps its secret behind a hash.
 *
 * A private field is the state of its class all the same, and the class
 * reads it and writes it as it reads any other field of its own.
 */
export class Vault {
    #secret: number;

    constructor(secret: number) {
        this.#secret = secret;
    }

    reveal(): number {
        return this.#secret;
    }

    change(value: number): void {
        this.#secret = value;
    }
}
