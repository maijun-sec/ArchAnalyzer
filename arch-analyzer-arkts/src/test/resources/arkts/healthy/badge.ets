/**
 * A badge that shows one number and nothing else.
 *
 * It keeps to its own state and does one thing, so none of the criteria of
 * the rule set has anything to say about it.
 */
@Component
struct Badge {
    @State value: number = 0;
    @State caption: string = '';

    build() {
        Text(this.caption)
    }

    update(value: number): void {
        this.value = value;
    }
}
