/**
 * A method with six parameters.
 *
 * nparam = 6, and the criterion of the rule is nparam > 5.
 */
export class ManyParameters {

    public combine(one: number, two: number, three: number,
                   four: number, five: number, six: number): number {
        return one + two + three + four + five + six;
    }
}
