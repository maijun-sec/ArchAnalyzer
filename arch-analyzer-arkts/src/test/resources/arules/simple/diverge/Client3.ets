import { DivergeTarget } from './DivergeTarget';

/**
 * A client that asks the diverging type for one thing.
 */
export class Client3 {

    public ask(target: DivergeTarget): number {
        return target.member3();
    }
}
