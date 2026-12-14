/**
 * A type that no file of the sample imports.
 *
 * The file is a script: it has no import and no export at the top level,
 * so its declarations are global, and the other file of the sample may
 * use them without an import.
 */
class Shared {
  private value: number = 0;

  /**
   * @returns the value
   */
  read(): number {
    return this.value;
  }
}
