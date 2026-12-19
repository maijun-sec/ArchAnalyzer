package rules.hierarchy.refused;

/**
 * The child that uses nothing of its parent.
 *
 * ancestors = 1, inherited_members = 2 and inherited_refused = 2. The share
 * of the inherited members that are neither used nor overridden is 1.0, and the
 * criterion of the rule is ancestors >= 1 and inherited_members > 0 and
 * inherited_refused / inherited_members > 0.5.
 */
public class Refuser extends RichParent {

    public void own() {
    }
}
