import { localTotal as total } from './local';

/**
 * A reader of the state of its own package, under the name the import
 * binds.
 */
export class Renamed {
    read() {
        return total;
    }
}
