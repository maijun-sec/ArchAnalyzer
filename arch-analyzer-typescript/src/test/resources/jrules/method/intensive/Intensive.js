import { First, Second, Third, Sparse } from './Types';

/**
 * A method that calls the twelve operations of three types.
 *
 * external_calls = 12 and external_types = 3. The criterion of the rule is
 * external_calls > 10 and external_types <= 3: the method calls a large
 * number of the operations of other types, and those calls concentrate in
 * three classes.
 */
class Intensive {

    /**
     * @param {First} first the first type
     * @param {Second} second the second type
     * @param {Third} third the third type
     * @returns {number} the sum of the operations
     */
    total(first, second, third) {
        return first.one() + first.two() + first.three() + first.four()
                + second.one() + second.two() + second.three() + second.four()
                + third.one() + third.two() + third.three() + third.four();
    }

    /**
     * @param {Sparse} sparse the type with three operations
     * @returns {number} the sum of the operations
     */
    sparse(sparse) {
        return sparse.one() + sparse.two() + sparse.three();
    }
}
