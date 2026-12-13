import { Customer } from '../shop/models';
import { Order } from '../shop/models';
import { Product } from '../shop/models';

export class Invoice {
    number: string;
    order: Order;
    customer: Customer;
    product: Product;
    tax: number;
    currency: string;
    issued: boolean;

    constructor(number: string,
                order: Order,
                customer: Customer,
                product: Product,
                tax: number,
                currency: string) {
        this.number = number;
        this.order = order;
        this.customer = customer;
        this.product = product;
        this.tax = tax;
        this.currency = currency;
        this.issued = false;
    }

    amount(): number {
        this.order.recalculate();
        return this.order.total + this.tax;
    }

    summary(customer: Customer): string {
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
        return sixth.toString();
    }
}
