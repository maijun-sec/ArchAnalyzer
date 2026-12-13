/**
 * A base that promises a method it does not carry out.
 *
 * An abstract method and the signature of an interface have no body, and
 * they stay the members they are.
 */
export abstract class Base {
    abstract describe(): string;

    protected label(): string {
        return 'base';
    }
}

/**
 * A shape, with the methods it promises.
 */
export interface Shape {
    area(): number;

    scale(factor: number): Shape;
}
