/**
 * A module that imports a type of the core with the import statement.
 */

import { Order } from '../domain/order';

export function use(order: Order): number {
  return order.total();
}
