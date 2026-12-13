import { Node } from './node';

/**
 * A report that walks a chain of nodes to reach a label.
 */
export class Report {
    root: Node | null = null;

    /**
     * The label of a node that lies five levels down the tree.
     */
    deep(node: Node): string {
        return node.child.child.child.child.child.text();
    }
}
