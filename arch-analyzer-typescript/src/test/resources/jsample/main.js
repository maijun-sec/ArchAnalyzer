import { Customer } from './models';
import { Order } from './models';
import { Product } from './models';

/**
 * The two functions that build the objects of the shop.
 *
 * They live in the file of the source root, so they belong to the root
 * package of the model.
 *
 * @param {string} name the name of the customer
 * @param {string} email the address of the customer
 * @returns {Customer} the customer that was built
 */
export function buildCustomer(name, email) {
    return new Customer(name, email, 'unknown', [], 0);
}

/**
 * @param {Customer} customer the customer of the order
 * @param {number} quantity the number of products
 * @returns {Order} the order that was built
 */
export function buildOrder(customer, quantity) {
    return new Order(customer, new Product('sku', 0, 0), quantity);
}
