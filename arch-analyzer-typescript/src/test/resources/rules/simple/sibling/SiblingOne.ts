import { Base } from './Base';

/**
 * The first of the two siblings.
 *
 * The body below is written twice, once in each sibling: the duplication
 * between the siblings is at least ten lines, so the criterion of the rule
 * is dup_lines_sibling >= 10.
 */
export class SiblingOne extends Base {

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
