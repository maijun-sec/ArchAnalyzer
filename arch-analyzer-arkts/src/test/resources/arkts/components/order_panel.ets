import { Order } from '../model/order';

/**
 * A panel that shows the orders and hands them out again.
 *
 * It carries the state of the screen and does nothing with it.
 */
@Component
struct OrderPanel {
    @Prop orders: Order[] = [];
    @Prop title: string = 'orders';
    @Prop count: number = 0;

    getOrders(): Order[] {
        return this.orders;
    }

    getTitle(): string {
        return this.title;
    }

    getCount(): number {
        return this.count;
    }

    build() {
        Column() {
            Text(this.title)
        }
    }
}
