import { Customer } from './models';
import { Order } from './models';
import { Product } from './models';

/**
 * The calculator of the price of an order.
 *
 * The body of priceOf is nested four levels deep, which is what the deep
 * nesting criterion looks for.
 */
export class PriceCalculator {
    discount: number;

    constructor(discount: number) {
        this.discount = discount;
    }

    priceOf(order: Order, customer: Customer, product: Product): number {
        if (order.quantity > 0) {
            if (customer.credit > 100 && customer.city !== 'unknown') {
                if (product.stock > 5) {
                    if (order.paid) {
                        return product.price * order.quantity * (1 - this.discount);
                    } else {
                        return product.price * order.quantity * 0.99;
                    }
                } else {
                    return product.price * order.quantity;
                }
            } else if (customer.credit > 10) {
                return product.price * order.quantity * 0.95;
            } else {
                return product.price * order.quantity * 0.8;
            }
        } else {
            return 0;
        }
    }
}
