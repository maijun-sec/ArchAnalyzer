import { Name } from './Name';
import { Ratio } from './Ratio';
import { Size } from './Size';

/**
 * A type that carries both groups in one signature.
 *
 * It carries the pair Name and Ratio whole and the pair Name and Size whole,
 * so clump_params = 2. The criterion of the rule is clump_params >= 2.
 */
export class ClumpCarrier {

    public carry(name: Name, ratio: Ratio, size: Size): void {
    }
}
