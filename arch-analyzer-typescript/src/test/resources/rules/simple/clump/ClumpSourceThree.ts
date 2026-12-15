import { Name } from './Name';
import { Ratio } from './Ratio';
import { Size } from './Size';

/**
 * A type that carries the two groups, once each.
 *
 * The pair Name and Ratio travels together in three signatures and so does
 * the pair Name and Size, so there are two groups.
 */
export class ClumpSourceThree {

    public take(name: Name, ratio: Ratio): void {
    }

    public give(name: Name, size: Size): void {
    }
}
