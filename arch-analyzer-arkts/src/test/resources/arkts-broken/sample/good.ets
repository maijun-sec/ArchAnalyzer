/**
 * A file that the compiler reads without a complaint.
 */
export class Good {
    name: string = '';

    greet(): string {
        return 'hello ' + this.name;
    }
}
