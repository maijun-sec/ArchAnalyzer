import { CalleeOne } from '../callee1/CalleeOne';
import { CalleeTwo } from '../callee2/CalleeTwo';
import { CalleeThree } from '../callee3/CalleeThree';
import { CalleeFour } from '../callee4/CalleeFour';
import { CalleeFive } from '../callee5/CalleeFive';

/**
 * The schizophrenic module of the sample.
 *
 * Five packages use it (the five callers) and it uses five packages (the five
 * callees), so ca = 5 and ce = 5 and its instability is one half. The criterion
 * of the schizophrenic module is ca >= 5 and ce >= 5.
 *
 * The class holds five members and delegates none of them: the delegation
 * count is zero and the member count is five, so the criterion of the middle
 * man (nom >= 2 and delegations >= nom - 1) does not hold.
 *
 * Three of the five members read the state of the class, so three of the ten
 * pairs of members are related and its cohesion is three tenths: the criterion
 * of the schizophrenic class (tcc < 0.2 and client_classes > 2) does not hold
 * either.
 */
export class Center {

    /** The state that the three members that count read. */
    private counter = 0;

    /** The member that talks to the first three of the five packages the module uses. */
    public one(callee: CalleeOne, second: CalleeTwo, third: CalleeThree): number {
        return callee.value() + second.amount() + third.total();
    }

    /** The member that talks to the fourth and the fifth of the five packages. */
    public two(callee: CalleeFour, other: CalleeFive): number {
        return callee.figure() + other.count();
    }

    /** The member that counts the packages the module uses. */
    public count(): number {
        return this.counter + 5;
    }

    /** The member that counts the packages that use the module. */
    public size(): number {
        return this.counter + 17;
    }

    /** The member that counts the packages on both sides. */
    public total(): number {
        return this.counter + 23;
    }
}
