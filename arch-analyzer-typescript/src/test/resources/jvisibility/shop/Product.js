/**
 * A product of the shop.
 *
 * JavaScript has no access control, so every member of this class is read
 * from everywhere the class itself is read. The hash in front of a name is
 * the one thing the language keeps to itself.
 */
export class Product {
    /** @type {string} */
    sku;

    /** @type {number} */
    price;

    /** @type {number} */
    #secret;

    /** The number of the products that were built. */
    static count = 0;

    /**
     * @param {string} sku the identifier of the product
     * @param {number} price the price of the product
     */
    constructor(sku, price) {
        this.sku = sku;
        this.price = price;
        this.#secret = 0;
        Product.count = Product.count + 1;
    }

    /** @returns {string} */
    getLabel() {
        return this.sku;
    }

    /** @returns {number} */
    get priceOf() {
        return this.price;
    }
}
