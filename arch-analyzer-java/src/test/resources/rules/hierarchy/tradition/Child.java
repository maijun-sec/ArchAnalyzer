package rules.hierarchy.tradition;

/**
 * The child that only takes the behaviour over.
 *
 * It replaces the one operation of the parent and adds none of its own:
 * noo_superclass = 1 and nnew = 0. The criterion of the rule is
 * noo_superclass >= 1 and nnew == 0.
 */
public class Child extends Parent {

    @Override
    public void work() {
    }
}
