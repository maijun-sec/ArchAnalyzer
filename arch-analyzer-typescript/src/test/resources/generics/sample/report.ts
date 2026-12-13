import { Box } from './box';
import { Order } from './order';

/**
 * A report of a box of orders.
 */
export class Report {
    /**
     * The report of a box of orders.
     *
     * The box and the order it holds are two types, and the member depends
     * on both of them.
     */
    describe(box: Box<Order>): string {
        return box.value.id;
    }
}
