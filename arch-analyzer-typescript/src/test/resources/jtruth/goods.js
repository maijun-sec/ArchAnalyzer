/**
 * The goods of the shop, the type the shop reads the state of.
 *
 * The attributes are public, so the shop reaches them directly and the
 * measure of the foreign data counts them.
 */
export class Goods {

    /** @type {number} The number of the goods. */
    count = 0;

    /** @type {number} The weight of the goods. */
    weight = 0;

    /** @type {number} The price of the goods. */
    price = 0;

    /**
     * The total price of the goods, with the shipping added.
     *
     * @param {number} shipping the shipping of the goods
     * @returns {number} the total price of the goods
     */
    total(shipping) {
        return this.price + shipping;
    }
}
