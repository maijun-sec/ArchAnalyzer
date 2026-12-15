namespace audit {
namespace core {

// The counter of the module.
int total = 0;

// The base of the hierarchy: it is abstract and it holds the state.
class Base {
public:
    // The state of the base.
    int seed;

    // Reads the state of the base: it is an accessor.
    virtual int value() {
        return seed;
    }

    virtual ~Base() {}
};

// The middle of the hierarchy.
class Middle : public Base {
public:
    // Doubles the value of the base.
    int twice() {
        return value() * 2;
    }
};

// The leaf of the hierarchy.
class Leaf : public Middle {
public:
    // Quadruples the value of the base.
    int quad() {
        return twice() * 2;
    }
};

// A contract.
class Contract {
public:
    // The operation of the contract.
    virtual int contract() = 0;

    virtual ~Contract() {}
};

// The type that keeps the contract.
class ContractImpl : public Contract {
public:
    // Keeps the contract.
    int contract() override {
        return 7;
    }
};

// An enumeration.
enum class Color { Red, Green, Blue };

// The counter of the module.
class Counter {
public:
    // Counts one more.
    int bump() {
        total = total + 1;
        return total;
    }
};

// The recursion.
class Recur {
public:
    // The factorial: the member calls itself.
    int fact(int n) {
        if (n <= 1) {
            return 1;
        }
        return n * fact(n - 1);
    }
};

// The type with two members of the same body.
class Twin {
public:
    // The first one.
    int one() {
        int a = 1;
        int b = 2;
        int c = 3;
        int d = 4;
        int e = 5;
        return a + b + c + d + e;
    }

    // The second one: the same body as the first one.
    int two() {
        int a = 1;
        int b = 2;
        int c = 3;
        int d = 4;
        int e = 5;
        return a + b + c + d + e;
    }
};

} // namespace core

namespace app {

// The type that uses the other namespace.
class App {
public:
    // Calls into the counter and into the contract.
    int use(core::Counter &counter, core::Contract &contract) {
        return counter.bump() + contract.contract();
    }
};

} // namespace app
} // namespace audit