/**
 * A collaborator in the default package, one directory below the root of
 * the sample.
 *
 * <p>It is in the default package on purpose: the file declares no package,
 * so the directory that holds it is the root under which the solver has to
 * look for it.
 */
class Helper {

    private int total;

    int add(int amount) {
        total = total + amount;
        return total;
    }

    int getTotal() {
        return total;
    }
}
