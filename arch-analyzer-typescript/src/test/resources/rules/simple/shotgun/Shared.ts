/**
 * A type whose attributes are read all over the place.
 *
 * Three attributes, and two of them are read by three other types:
 * noa = 3 and shared_attributes = 2. The criterion of the rule is
 * shared_attributes >= 2 and noa >= 3.
 */
export class Shared {

    public first: number = 1;

    public second: number = 2;

    public third: number = 3;
}
