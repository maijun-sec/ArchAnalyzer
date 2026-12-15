import { Shared } from './Shared';

/**
 * A type that reads two attributes of the shared one.
 */
class Reader3 {

    /**
     * @param {Shared} shared the type that is read
     * @returns {number} the sum of the attributes
     */
    read(shared) {
        return shared.first + shared.second;
    }
}
