#include <string>

namespace core {

// The type with the accessor: it reads its own state and nothing else.
class Holder {
public:
    // The state of the type.
    int value;

    // Reads the state of the type: it is an accessor.
    int getValue() {
        return value;
    }
};

// The base of the hierarchy: the type that derives from it overrides its member.
class Base {
public:
    // Describes the type.
    virtual std::string describe() {
        return "base";
    }

    virtual ~Base() {}
};

// The type that overrides the member of its base.
class Derived : public Base {
public:
    // Describes the type.
    std::string describe() {
        return "derived";
    }
};

// The type that holds the data that the other package reads.
class Helper {
public:
    // The first attribute that the readers read.
    int one;

    // The second attribute that the readers read.
    int two;

    // The third attribute that the readers read.
    int three;
};

// The second type of the pair of parameters that travel together.
class Counter {
public:
    // The state of the counter.
    int count;
};

// The type that is abstract in the language that has abstract classes.
class Sketch {
public:
    // The state of the sketch.
    int mark;
};

// The type that is an alias in the language that has type aliases.
class Alias {
public:
    // The state of the alias.
    int value;
};

}  // namespace core

namespace app {

// The first of the three readers: they take the same pair of parameters.
class ReaderOne {
public:
    // Reads the state of the helper of the other package.
    int read(core::Helper helper, core::Counter counter) {
        return helper.one + helper.two + helper.three;
    }
};

// The second of the three readers.
class ReaderTwo {
public:
    // Reads the state of the helper of the other package.
    int read(core::Helper helper, core::Counter counter) {
        return helper.one + helper.two + helper.three;
    }
};

// The third of the three readers.
class ReaderThree {
public:
    // Reads the state of the helper of the other package.
    int read(core::Helper helper, core::Counter counter) {
        return helper.one + helper.two + helper.three;
    }
};

// The caller that fills the parameters of the readers.
class Caller {
public:
    // Calls the three readers with a helper and with a counter.
    int call() {
        core::Helper helper;
        core::Counter counter;
        ReaderOne one;
        ReaderTwo two;
        ReaderThree three;
        return one.read(helper, counter)
                + two.read(helper, counter)
                + three.read(helper, counter);
    }
};

}  // namespace app
