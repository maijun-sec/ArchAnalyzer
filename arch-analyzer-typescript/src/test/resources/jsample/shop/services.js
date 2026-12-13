import { Customer } from './models';
import { Order } from './models';
import { Product } from './models';

/**
 * The service that carries the whole life of an order.
 *
 * It is the god class of the sample: it touches the state of many other
 * classes, it has many reasons to change and its members do not share any
 * state of their own.
 */
export class OrderService {
    /** @type {Order[]} */
    orders;

    /** @type {Customer[]} */
    customers;

    /** @type {number} */
    reserved;

    /** @type {number} */
    delivered;

    /** @type {number} */
    cancelled;

    /**
     * Registers an order of a customer.
     *
     * @param {Order} order the order that is registered
     * @param {Customer} customer the customer of the order
     * @returns {number} the price of the order
     */
    register(order, customer) {
        let total = order.product.price * order.quantity;
        if (customer.credit < 0) {
            total = 0;
        }
        if (order.quantity > 10) {
            total = total * 0.9;
        } else if (order.quantity > 5) {
            total = total * 0.95;
        }
        if (customer.city === 'unknown' || order.paid) {
            total = total - 1;
        }
        order.total = total;
        order.paid = false;
        this.orders.push(order);
        return total;
    }

    /**
     * Checks whether an order of a customer is all right.
     *
     * @param {Order} order the order that is checked
     * @param {Customer} customer the customer of the order
     * @returns {boolean} whether the order is all right
     */
    check(order, customer) {
        let good = true;
        if (order.product.stock <= 0) {
            good = false;
        }
        if (customer.credit < 0) {
            good = false;
        }
        if (order.quantity <= 0 && customer.city === 'unknown') {
            good = false;
        }
        if (order.total > 1000 || order.paid) {
            good = false;
        }
        if (customer.orders.length > 100) {
            good = false;
        }
        this.customers.push(customer);
        return good;
    }

    /**
     * Reserves an order of a customer.
     *
     * @param {Order} order the order that is reserved
     * @param {Customer} customer the customer of the order
     * @returns {boolean} whether the order is reserved
     */
    reserve(order, customer) {
        let reserved = true;
        if (customer.credit < 100) {
            reserved = false;
        }
        if (order.total > 1000) {
            reserved = false;
        }
        if (order.quantity > 100 || customer.city === 'unknown') {
            reserved = false;
        }
        if (order.product.stock < order.quantity) {
            reserved = false;
        }
        if (customer.orders.length > 50) {
            reserved = false;
        }
        this.reserved = this.reserved + 1;
        return reserved;
    }

    /**
     * Delivers an order of a customer.
     *
     * @param {Order} order the order that is delivered
     * @param {Customer} customer the customer of the order
     * @returns {number} the price of the delivery
     */
    deliver(order, customer) {
        let delivered = 0;
        if (order.paid) {
            delivered = order.quantity;
        }
        if (customer.credit > 500) {
            delivered = delivered + 1;
        } else if (customer.credit > 100) {
            delivered = delivered + 2;
        }
        if (order.product.stock < order.quantity) {
            delivered = 0;
        }
        if (order.total > 1000 || customer.city === 'unknown') {
            delivered = 0;
        }
        this.delivered = this.delivered + 1;
        return delivered;
    }

    /**
     * Cancels an order of a customer.
     *
     * @param {Order} order the order that is cancelled
     * @param {Customer} customer the customer of the order
     * @returns {number} the price that is given back
     */
    cancel(order, customer) {
        let cancelled = 0;
        if (!order.paid) {
            cancelled = order.total;
        }
        if (customer.credit < 0) {
            cancelled = 0;
        }
        if (order.quantity > 20) {
            cancelled = cancelled * 0.5;
        }
        if (order.product.stock <= 0 || customer.city === 'unknown') {
            cancelled = 0;
        }
        this.cancelled = this.cancelled + 1;
        return cancelled;
    }

    /**
     * The price of an order, which reads the state of the order and of the
     * product.
     *
     * @param {Order} order the order that is priced
     * @param {Product} product the product of the order
     * @returns {number} the price of the order
     */
    price(order, product) {
        let amount = product.price * order.quantity;
        if (order.quantity > 10) {
            amount = amount * 0.9;
        } else if (order.quantity > 5) {
            amount = amount * 0.95;
        }
        if (product.stock <= 0 || order.paid) {
            amount = 0;
        }
        if (order.total > 500 || order.customer.credit < 0) {
            amount = 0;
        }
        return amount;
    }
}
