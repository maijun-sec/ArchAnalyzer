import { Shared } from './Shared';

/**
 * A type that reads two attributes of the shared one.
 */
export class Reader2 {

    public read(shared: Shared): number {
        return shared.first + shared.second;
    }
}
