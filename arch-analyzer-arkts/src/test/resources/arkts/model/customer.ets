import { Order } from './order';

/**
 * A customer of the shop.
 *
 * The customers and the orders know each other, and each of them asks the
 * other for what it needs.
 */
export class Customer {
    name: string = '';
    address: string = '';
    orders: Order[] = [];

    /**
     * The name of the customer, the way the screens show it.
     */
    displayName(): string {
        return this.name;
    }

    /**
     * The description of one order of the customer.
     */
    orderSummary(order: Order): string {
        return order.describe();
    }

    /**
     * The sum of the orders of the customer.
     */
    totalValue(): number {
        let total = 0;
        for (const order of this.orders) {
            total = total + order.total;
        }
        return total;
    }
}
