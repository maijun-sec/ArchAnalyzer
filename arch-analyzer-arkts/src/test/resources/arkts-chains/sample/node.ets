/**
 * A node of a tree.
 *
 * A node knows the node below it, and it knows how to write its own label.
 */
export class Node {
    child: Node | null = null;
    label: string = '';

    text(): string {
        return this.label;
    }
}
