import { total } from '../source/Values';

/**
 * A type that reads a global variable of another package.
 *
 * cross_package_global_accesses = 1, and the criterion of the rule is
 * cross_package_global_accesses >= 1.
 */
class Reader {

    read() {
        return total;
    }
}
