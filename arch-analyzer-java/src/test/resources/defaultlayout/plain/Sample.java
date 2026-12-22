/**
 * A sample in the default package, one directory below the root of the
 * sample.
 *
 * <p>The sample calls into a collaborator and reads its state, so that the
 * model has to hold the calls, the accesses and the reference between the
 * two types.
 */
public class Sample {

    private Helper helper = new Helper();

    private int counter;

    public int run(int first) {
        helper.add(first);
        counter = counter + helper.getTotal();
        return counter;
    }
}
