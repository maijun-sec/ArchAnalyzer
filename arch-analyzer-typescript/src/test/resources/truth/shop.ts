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

    /** A public attribute: it is visible to everyone. */
    public open: number = 0;

    /** A private attribute: it is visible to the class alone. */
    private closed: number = 0;

    /**
     * Reads the state of the shop and adds the price of the goods.
     *
     * The complexity is three: the method has two decisions, so the
     * complexity is one plus two. The nesting is two, because the second
     * decision sits inside the first one.
     */
    price(goods: Goods, limit: number): number {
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
    count(): void {
        this.closed = this.closed + 1;
    }

    /**
     * Reads the public attribute of the shop.
     *
     * The method does nothing but read the state of its own class, so it
     * is an accessor.
     */
    getOpen(): number {
        return this.open;
    }

    /**
     * A static helper that adds two numbers.
     */
    static add(left: number, right: number): number {
        return left + right;
    }
}
