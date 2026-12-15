/**
 * The goods of the shop, the type the shop reads the state of.
 *
 * The attributes are public, so the shop reaches them directly and the
 * measure of the foreign data counts them.
 */
export class Goods {

    /** The number of the goods. */
    public count: number = 0;

    /** The weight of the goods. */
    public weight: number = 0;

    /** The price of the goods. */
    public price: number = 0;

    /**
     * The total price of the goods, with the shipping added.
     */
    total(shipping: number): number {
        return this.price + shipping;
    }
}
