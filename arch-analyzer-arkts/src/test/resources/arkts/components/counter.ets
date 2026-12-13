import { Order } from '../model/order';

/**
 * The counter of the orders of the shop.
 *
 * The state of the counter is the state of the screen, and the orders are
 * handed to it from the outside.
 */
@Entry
@Component
struct CounterView {
    @State count: number = 0;
    @State label: string = 'orders';
    @Prop orders: Order[] = [];

    private secret: string = '';

    build() {
        Column() {
            Text(this.label)
            Text(this.count.toString())
        }
    }

    increment(by: number): number {
        this.count = this.count + by;
        return this.count;
    }

    /**
     * The report of an order, which reads the state of the order and
     * nothing else.
     */
    report(order: Order): string {
        const text = order.id + ':' + order.customer + ':' + order.total + ':'
            + order.paid + ':' + order.quantity + ':' + order.discount;
        return text;
    }

    /**
     * The refresh of the screen, which only the screen itself may call.
     */
    private refresh(): void {
        this.count = 0;
    }
}
