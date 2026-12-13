/**
 * A line of an order.
 *
 * A line says what an order is made of, and the amount of it.
 */
export class Line {
    label: string = '';
    amount: number = 0;

    total(): number {
        return this.amount;
    }
}

/**
 * A line of an order that carries a discount.
 */
export class DiscountedLine extends Line {
    discount: number = 0;

    total(): number {
        return this.amount - this.discount;
    }

    saved(): number {
        return this.discount;
    }
}
