import { limit as allowance } from './local';

/**
 * A reader that reads the global of its own package under another name.
 *
 * The import binds the global under another name, and the name that stands
 * in the body is the one of the import.
 */
export class Renamed {
    total(): number {
        return allowance;
    }
}
