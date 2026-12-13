/**
 * The logger of the shop.
 */
export class Logger {
    messages: string[] = [];

    write(message: string): void {
        this.messages.push(message);
    }
}
