import { Name } from './Name';
import { Ratio } from './Ratio';
import { Size } from './Size';

/**
 * A type that carries both groups in one signature.
 *
 * It carries the pair Name and Ratio whole and the pair Name and Size whole,
 * so clump_params = 2. The criterion of the rule is clump_params >= 2.
 */
class ClumpCarrier {

    /**
     * @param {Name} name the name of the group
     * @param {Ratio} ratio the ratio of the group
     * @param {Size} size the size of the group
     */
    carry(name, ratio, size) {
    }
}
