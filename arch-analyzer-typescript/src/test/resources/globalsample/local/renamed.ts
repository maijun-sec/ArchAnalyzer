import { localTotal as total } from './local';

/**
 * A reader of the state of its own package, under the name the import
 * binds.
 *
 * The variable it reads is the global variable of another file of the
 * package, so the dependency stays inside the package as well.
 */
export class Renamed {
    read(): number {
        return total;
    }
}
