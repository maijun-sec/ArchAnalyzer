/**
 * Two members that write the same five lines.
 *
 * The block of five lines is written twice, so the duplication is ten lines
 * and the criterion of the rule is dup_lines >= 10.
 */
export class CopyPaste {

    public first(start: number): number {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        return five;
    }

    public second(start: number): number {
        let one = start + 1;
        let two = one + 1;
        let three = two + 1;
        let four = three + 1;
        let five = four + 1;
        return five;
    }
}
