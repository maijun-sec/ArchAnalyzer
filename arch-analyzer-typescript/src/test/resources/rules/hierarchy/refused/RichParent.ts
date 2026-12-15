/**
 * The parent that carries state.
 */
export class RichParent {

    /** The state that the child never touches. */
    protected secret: number = 1;

    public work(): void {
    }
}
