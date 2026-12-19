import { First, Second, Third, Sparse } from './Types';

/**
 * A method that calls the twelve operations of three types.
 *
 * external_calls = 12 and external_types = 3. The criterion of the rule is
 * external_calls > 10 and external_types <= 3: the method calls a large
 * number of the operations of other types, and those calls concentrate in
 * three classes.
 */
export class Intensive {

    public total(first: First, second: Second, third: Third): number {
        return first.one() + first.two() + first.three() + first.four()
                + second.one() + second.two() + second.three() + second.four()
                + third.one() + third.two() + third.three() + third.four();
    }

    /**
     * A method that calls three operations of one type: too few calls to be
     * an intensive coupling, even though they are of the same type.
     */
    public sparse(sparse: Sparse): number {
        return sparse.one() + sparse.two() + sparse.three();
    }
}
