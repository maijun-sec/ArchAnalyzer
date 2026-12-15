package rules.simple.dup;

/**
 * Two members that write the same five lines.
 *
 * The block of five lines is written twice, so dup_lines = 10 and the
 * criterion of the rule is dup_lines >= 10.
 */
public class CopyPaste {

    public int first(int start) {
        int one = start + 1;
        int two = one + 1;
        int three = two + 1;
        int four = three + 1;
        int five = four + 1;
        return five;
    }

    public int second(int start) {
        int one = start + 1;
        int two = one + 1;
        int three = two + 1;
        int four = three + 1;
        int five = four + 1;
        return five;
    }
}
