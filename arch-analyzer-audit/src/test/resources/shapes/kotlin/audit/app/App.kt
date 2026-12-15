package audit.app

import audit.core.Contract
import audit.core.Counter

/** The type that uses the other module. */
class App {

    /** Calls into the counter and into the contract. */
    fun use(counter: Counter, contract: Contract): Int {
        return counter.bump() + contract.contract()
    }
}