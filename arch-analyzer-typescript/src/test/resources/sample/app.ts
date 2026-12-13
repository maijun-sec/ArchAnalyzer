import { Customer } from './shop/models';
import { Order } from './shop/models';
import { Product } from './shop/models';

/**
 * The two functions that build the objects of the shop.
 *
 * They live in the file of the source root, so they belong to the root
 * package of the model.
 */
export function buildCustomer(name: string, email: string): Customer {
    return new Customer(name, email, 'unknown', [], 0);
}

export function buildOrder(customer: Customer, quantity: number): Order {
    return new Order(customer, new Product('sku', 0, 0), quantity);
}
