import { Customer } from './customer';
import { Logger } from './logger';

/**
 * A coupon of the shop.
 *
 * The coupon knows the customer it belongs to. The logger of the shop
 * is imported, but nothing in the file uses it.
 */
export class Coupon {
    code: string = '';
    customer: Customer | null = null;

    describe(): string {
        return this.code;
    }
}
