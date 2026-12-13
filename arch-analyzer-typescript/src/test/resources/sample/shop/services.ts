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
    orders: Order[];
    customers: Customer[];
    problems: string[];
    prices: number[];
    reserved: number;
    delivered: number;
    cancelled: number;
    refunded: number;
    reported: number;
    settled: number;
    archived: number;
    renewed: number;

    constructor() {
        this.orders = [];
        this.customers = [];
        this.problems = [];
        this.prices = [];
        this.reserved = 0;
        this.delivered = 0;
        this.cancelled = 0;
        this.refunded = 0;
        this.reported = 0;
        this.settled = 0;
        this.archived = 0;
        this.renewed = 0;
    }

    public register(order: Order, customer: Customer): number {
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

    check(order: Order, customer: Customer): boolean {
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

    price(order: Order, product: Product): number {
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
        this.prices.push(amount);
        return amount;
    }

    reserve(order: Order, customer: Customer): boolean {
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
        this.reserved++;
        return reserved;
    }

    deliver(order: Order, customer: Customer): number {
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
        this.delivered++;
        return delivered;
    }

    cancel(order: Order, customer: Customer): number {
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
        this.cancelled++;
        return cancelled;
    }

    refund(order: Order, customer: Customer): number {
        let refunded = 0;
        if (order.paid) {
            refunded = order.total;
        }
        if (customer.city === 'unknown') {
            refunded = 0;
        }
        if (order.total > 500 || customer.credit < 50) {
            refunded = refunded * 0.5;
        }
        if (order.product.stock <= 0) {
            refunded = 0;
        }
        if (order.quantity > 50) {
            refunded = 0;
        }
        this.refunded++;
        return refunded;
    }

    settle(order: Order, customer: Customer): number {
        let settled = 0;
        if (order.paid) {
            settled = order.total;
        }
        if (customer.credit < 100) {
            settled = 0;
        }
        if (order.quantity > 20 && customer.city === 'unknown') {
            settled = 0;
        }
        if (order.product.stock <= 0) {
            settled = 0;
        }
        if (customer.orders.length > 20) {
            settled = 0;
        }
        this.settled++;
        return settled;
    }

    archive(order: Order, customer: Customer): boolean {
        let archived = false;
        if (order.paid && order.total > 0) {
            archived = true;
        }
        if (customer.credit < 0) {
            archived = false;
        }
        if (order.product.stock <= 0) {
            archived = false;
        }
        if (customer.orders.length > 100) {
            archived = false;
        }
        this.archived++;
        return archived;
    }

    renew(order: Order, customer: Customer): number {
        let renewed = 0;
        if (customer.credit > 100) {
            renewed = order.total;
        }
        if (order.quantity > 10 || customer.city === 'unknown') {
            renewed = 0;
        }
        if (order.product.stock <= 0) {
            renewed = 0;
        }
        if (order.paid) {
            renewed = renewed + 1;
        }
        this.renewed++;
        return renewed;
    }

    report(customer: Customer): string {
        const orders = customer.orders.length;
        const stock = customer.credit;
        const extra = customer.city;
        const total = customer.credit;
        const city = customer.city;
        const name = customer.name;
        const lines = total + city + name;
        const first = lines.length;
        const second = first + 1;
        const third = second + 2;
        const fourth = third + 3;
        const fifth = fourth + 4;
        const sixth = fifth + 5;
        this.reported++;
        return sixth.toString();
    }
}
