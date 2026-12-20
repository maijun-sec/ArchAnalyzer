import { Order } from './barrel';

/**
 * The page that builds an order.
 */
export function page(): number {
    const order = new Order();
    return order.total();
}
