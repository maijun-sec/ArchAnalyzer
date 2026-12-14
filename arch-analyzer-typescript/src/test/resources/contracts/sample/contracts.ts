export interface Handler {
  handle(): void;
}

export interface Controller extends Handler {
  handle(): void;
}

export class Base {
  shared(): void {}
}

// The interface is a contract and not a base class: the class has to
// provide the operations, but it inherits nothing from the interface.
export class Service extends Base implements Controller {
  handle(): void {}
}
