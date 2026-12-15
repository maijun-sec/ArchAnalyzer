package com.example.truth;

/**
 * The sample of the ground truth of the measures.
 *
 * <p>Every number of this file can be counted by hand, and the test of the
 * measures compares the numbers of the tool with them. The file is small on
 * purpose: a value that cannot be checked with a pencil is a value that
 * cannot be trusted.
 *
 * <p>The class carries a public attribute, a private attribute and a static
 * attribute, so that the counts of the attributes and the counts of the
 * public ones are three different numbers.
 */
public class Shop {

    /** A public attribute: it is visible to everyone. */
    public int open;

    /** A private attribute: it is visible to the class alone. */
    private int closed;

    /** A static attribute: it is the state the whole class shares. */
    public static int shared;

    /**
     * Reads the state of the shop and adds the price of the goods.
     *
     * <p>The complexity is three: the method has two decisions, so the
     * complexity is one plus two. The nesting is two, because the second
     * decision sits inside the first one.
     *
     * @param goods the goods to add
     * @param limit the limit of the basket
     * @return the price of the basket
     */
    public int price(Goods goods, int limit) {
        int result = open;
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
     * <p>The complexity is one and the nesting is zero: there is no decision
     * in the body.
     */
    public void count() {
        closed = closed + 1;
    }

    /**
     * Reads the public attribute of the shop.
     *
     * <p>The method does nothing but read the state of its own class, so it
     * is an accessor.
     *
     * @return the number of the goods that are open
     */
    public int getOpen() {
        return open;
    }

    /**
     * A static helper that adds two numbers.
     *
     * @param left the number on the left
     * @param right the number on the right
     * @return the sum of the two numbers
     */
    public static int add(int left, int right) {
        return left + right;
    }
}
