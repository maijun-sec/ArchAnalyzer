/**
 * A component that is written as a class.
 *
 * The element that names it builds it, so the constructor of the component
 * is called and the component is a type the page depends on.
 */
export class Card {
    title: string;

    constructor(title: string) {
        this.title = title;
    }

    render(): string {
        return this.title;
    }
}
