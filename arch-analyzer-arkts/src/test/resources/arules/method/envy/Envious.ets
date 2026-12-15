import { Bag } from './Bag';

/**
 * A method that cares more about the bag than about its own class.
 *
 * It reads six attributes of another class and none of its own: atfd = 6,
 * fdp = 1 and laa = 0. The criterion of the rule is fdp <= 5 and
 * atfd > 5 and laa < 0.333.
 */
export class Envious {

    public total(bag: Bag): number {
        return bag.one + bag.two + bag.three + bag.four + bag.five + bag.six;
    }
}
