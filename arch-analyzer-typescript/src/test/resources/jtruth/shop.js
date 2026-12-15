/**
 * The sample of the ground truth of the measures.
 *
 * Every number of this file can be counted by hand, and the test of the
 * measures compares the numbers of the tool with them. The file is small on
 * purpose: a value that cannot be checked with a pencil is a value that
 * cannot be trusted.
 */
import { Goods } from './goods';

export class Shop {

    /** @type {number} A public attribute: it is visible to everyone. */
    open = 0;

    /** @type {number} A private attribute: it is visible to the class alone. */
    closed = 0;

    /**
     * Reads the state of the shop and adds the price of the goods.
     *
     * The complexity is three: the method has two decisions, so the
     * complexity is one plus two. The nesting is two, because the second
     * decision sits inside the first one.
     *
     * @param {Goods} goods the goods of the basket
     * @param {number} limit the limit of the basket
     * @returns {number} the price of the basket
     */
    price(goods, limit) {
        let result = this.open;
        if (goods.count > limit) {
            if (goods.weight > 0) {
                result = result + goods.price;
            } else {
                result = result - 1;
            }
        } else {
            result = 0;
        }
        return result;
    }

    /**
     * Counts one more.
     *
     * The complexity is one and the nesting is zero: there is no decision
     * in the body.
     */
    count() {
        this.closed = this.closed + 1;
    }

    /**
     * Reads the public attribute of the shop.
     *
     * The method does nothing but read the state of its own class, so it
     * is an accessor.
     *
     * @returns {number} the number of the goods that are open
     */
    getOpen() {
        return this.open;
    }

    /**
     * A static helper that adds two numbers.
     *
     * @param {number} left the number on the left
     * @param {number} right the number on the right
     * @returns {number} the sum of the two numbers
     */
    static add(left, right) {
        return left + right;
    }
}
