import { Order } from '../model/order';

/**
 * The money of the shop, written the way the screens show it.
 */
export function formatMoney(value: number): string {
    return value.toFixed(2) + ' EUR';
}

/**
 * The number of the orders that were paid.
 */
export function countPaid(orders: Order[]): number {
    let count = 0;
    for (const order of orders) {
        if (order.paid) {
            count = count + 1;
        }
    }
    return count;
}
