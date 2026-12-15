import { DivergeTarget } from './DivergeTarget';

/**
 * A client that asks the diverging type for one thing.
 */
export class Client4 {

    public ask(target: DivergeTarget): number {
        return target.member4();
    }
}
