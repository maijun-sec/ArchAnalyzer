/**
 * A panel that writes a tree of the user interface.
 *
 * The tree is written with the builders of ArkUI: the column that holds it,
 * the text in it and the row with the button.
 */
@Component
struct Panel {
    build() {
        Column() {
            Text('hello')
            Row() {
                Button('ok')
            }
        }
    }
}
