import { Customer } from './customer';

/**
 * An order of the shop.
 *
 * The state of an order is the state of the system, and the screens of the
 * system read it.
 */
export class Order {
    id: string = '';
    customer: string = '';
    total: number = 0;
    paid: boolean = false;
    quantity: number = 0;
    discount: number = 0;
    owner: Customer | null = null;

    /**
     * The description of an order, the way the screens show it.
     */
    describe(): string {
        return this.id + ':' + this.total;
    }

    /**
     * The name of the customer the order belongs to.
     */
    ownerName(): string {
        if (this.owner === null) {
            return '';
        }
        return this.owner.displayName();
    }
}
