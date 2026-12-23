/**
 * The type that calls into a receiver that may be there and may not.
 */
export class OptionalChain {

    /**
     * Calls into the receiver only when it is there: the optional chain is
     * an alternative path of its own.
     */
    public chained(receiver: { amount: number } | null): number {
        return receiver?.amount ?? 0;
    }

    /**
     * Calls into a receiver that is always there: no alternative path.
     */
    public plain(receiver: { amount: number }): number {
        return receiver.amount;
    }
}
