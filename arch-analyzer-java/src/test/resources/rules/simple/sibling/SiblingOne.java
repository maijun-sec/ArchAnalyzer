package rules.simple.sibling;

/**
 * The parent the two siblings share.
 */
class Base {
}

/**
 * The first of the two siblings.
 *
 * The body below is written twice, once in each sibling: the duplication
 * between the siblings is at least ten lines, so the criterion of the rule
 * is dup_lines_sibling >= 10.
 */
public class SiblingOne extends Base {

    public int compute(int start) {
        int one = start + 1;
        int two = one + 1;
        int three = two + 1;
        int four = three + 1;
        int five = four + 1;
        int six = five + 1;
        int seven = six + 1;
        int eight = seven + 1;
        int nine = eight + 1;
        return nine;
    }
}

/**
 * The second of the two siblings: it writes the same lines.
 */
class SiblingTwo extends Base {

    public int compute(int start) {
        int one = start + 1;
        int two = one + 1;
        int three = two + 1;
        int four = three + 1;
        int five = four + 1;
        int six = five + 1;
        int seven = six + 1;
        int eight = seven + 1;
        int nine = eight + 1;
        return nine;
    }
}
