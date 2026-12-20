/**
 * A screen whose own function carries the name of a builder.
 *
 * The name belongs to the screen and not to the framework, so the call of
 * it is a call of the screen.
 */
@Component
struct Screen {
    build() {
        Column() {
            label('hello')
        }
    }

    private label(value: string): string {
        const Text = (input: string): string => input;
        return Text(value);
    }
}
