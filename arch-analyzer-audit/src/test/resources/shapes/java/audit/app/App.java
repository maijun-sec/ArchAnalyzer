package audit.app;

import audit.core.Contract;
import audit.core.Counter;

/**
 * The type that uses the other module.
 */
public class App {

    /** Calls into the counter and into the contract. */
    public int use(Counter counter, Contract contract) {
        return counter.bump() + contract.contract();
    }
}