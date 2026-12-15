/**
 * A method with four levels of nesting.
 *
 * max_nesting = 4, and the criterion of the rule is max_nesting >= 4.
 */
export class DeeplyNested {

    public nested(value: number): number {
        if (value > 0) {
            if (value > 1) {
                if (value > 2) {
                    if (value > 3) {
                        return 4;
                    }
                }
            }
        }
        return 0;
    }
}
