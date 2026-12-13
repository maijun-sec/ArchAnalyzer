/**
 * A class that declares one of its methods twice: once as a signature and
 * once as the body that carries it out.
 *
 * The two declarations are one member, and the member is the body: the
 * signature says that the method exists, and the body says what it does.
 */
export class Formatter {
    private prefix: string;

    constructor(prefix: string) {
        this.prefix = prefix;
    }

    format(value: string): string;
    format(value: string): string {
        if (value.length === 0) {
            return this.prefix;
        }
        return this.prefix + value;
    }

    describe(): string {
        return this.format('x');
    }
}
