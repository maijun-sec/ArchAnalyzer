import { Base } from './Base';

/**
 * The second of the two siblings: it writes the same lines.
 */
export class SiblingTwo extends Base {

    public compute(start: number): number {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        let six = five + 1;
        let seven = six + 1;
        let eight = seven + 1;
        let nine = eight + 1;
        return nine;
    }
}
