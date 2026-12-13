/**
 * A panel that is written the modern way.
 *
 * The state, the event and the monitor of the second version are decorators
 * of the language of the user interface as well, so the frontend has to know
 * them: a source that is correct must not be reported as wrong.
 */
@ComponentV2
struct Panel {
    @Local title: string = 'panel';
    @Local count: number = 0;

    @Event
    onTap() {
        this.count = this.count + 1;
    }

    @Monitor('count')
    onCountChanged() {
    }

    build() {
        Column() {
            Text(this.title)
        }
    }
}
