/**
 * The type that calls into a receiver that may be there and may not.
 */
export class OptionalChain {

    /**
     * Calls into the receiver only when it is there: the optional chain is
     * an alternative path of its own.
     */
    chained(receiver) {
        return receiver?.amount ?? 0;
    }

    /**
     * Calls into a receiver that is always there: no alternative path.
     */
    plain(receiver) {
        return receiver.amount;
    }
}
