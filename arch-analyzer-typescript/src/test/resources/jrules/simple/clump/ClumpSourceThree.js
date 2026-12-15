import { Name } from './Name';
import { Ratio } from './Ratio';
import { Size } from './Size';

/**
 * A type that carries the two groups, once each.
 *
 * The pair Name and Ratio travels together in three signatures and so does
 * the pair Name and Size, so there are two groups.
 */
class ClumpSourceThree {

    /**
     * @param {Name} name the name of the group
     * @param {Ratio} ratio the ratio of the group
     */
    take(name, ratio) {
    }

    /**
     * @param {Name} name the name of the group
     * @param {Size} size the size of the group
     */
    give(name, size) {
    }
}
