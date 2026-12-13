export class Counter {
    private count: number;
    private label: string;

    constructor(label: string) {
        this.label = label;
        this.count = 0;
    }

    private increment(): void {
        // A comment that carries no code and does not count as a line of it.
        this.count = this.count + 1;
    }

    public getCount(): number {
        return this.count;
    }

    public getLabel(): string {
        return this.label;
    }
}

/**
 * A group of counters.
 *
 * It is small, it keeps to its own state and it does one thing, so none of
 * the criteria of the rule set has anything to say about it.
 */
export class CounterGroup {
    private counters: Counter[];
    private total: number;

    constructor() {
        this.counters = [];
        this.total = 0;
    }

    add(counter: Counter): void {
        this.counters.push(counter);
        this.total = this.total + 1;
    }

    sum(): number {
        let sum = 0;
        for (const counter of this.counters) {
            sum = sum + counter.getCount();
        }
        return sum;
    }

    size(): number {
        return this.counters.length;
    }

    /**
     * A chain of calls: the label of a counter, trimmed and raised.
     */
    chain(counter: Counter): string {
        return counter.getLabel().trim().toUpperCase();
    }
}
