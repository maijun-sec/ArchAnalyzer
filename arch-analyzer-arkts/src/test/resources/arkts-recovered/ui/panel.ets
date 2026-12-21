/**
 * A panel that writes a tree of the user interface.
 *
 * The attributes of a node of the tree are written in a chain, and the
 * chain may follow the block of the node as well. The compiler of ArkTS
 * does not know that syntax, so the file is read as far as the compiler
 * recovered it: the declarations of the file are in the model all the same.
 */
@Component
struct Panel {
    @State count: number = 0;

    build() {
        Column() {
            Text('hello')
                .fontSize(16)
        }
        .justifyContent(FlexAlign.Center)
    }
}
