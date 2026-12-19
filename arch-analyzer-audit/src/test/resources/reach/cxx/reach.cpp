namespace config {

// The budget of the program: the other package reads it.
int budget = 10;

// The settings of the program: the other package reads its state.
class Settings {
public:
    // The rate that the other package reads.
    int rate;

    virtual ~Settings() {}
};


// The third twin: it is in the other namespace, so the two namespaces write
// the same lines.
class TwinThree {
public:
    // The body that the other twin writes as well.
    int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int result = sum + amount;
        return result;
    }
};

}  // namespace config

namespace core {

// The base of the hierarchy: it holds the state that the middle reads.
class Base {
public:
    // The state of the base.
    int total;

    // Reads the state of the base.
    virtual int value(int amount) {
        return total + amount;
    }

    virtual ~Base() {}
};

// The middle: it reads the state of its ancestor.
class Middle : public Base {
public:
    // Reads the state of the ancestor.
    int use(int amount) {
        return total + amount;
    }
};

// The first of the two twins: they write the same lines.
class TwinOne : public Base {
public:
    // The body that the other twin writes as well.
    int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int result = sum + amount;
        return result;
    }
};

// The second of the two twins.
class TwinTwo : public Base {
public:
    // The body that the other twin writes as well.
    int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int result = sum + amount;
        return result;
    }
};

// The registry: three types read its state.
class Registry {
public:
    // The state that three types read.
    int count;

    // Hands the registry over.
    Registry next() {
        return *this;
    }

    // Reads the state of the registry.
    int read() {
        return count;
    }

    virtual ~Registry() {}
};

// The first reader of the shared state.
class ReaderOne {
public:
    // Reads the state of the registry.
    int read(Registry registry, config::Settings settings) {
        return registry.count;
    }
};

// The second reader of the shared state.
class ReaderTwo {
public:
    // Reads the state of the registry.
    int read(Registry registry, config::Settings settings) {
        return registry.count;
    }
};

// The third reader of the shared state.
class ReaderThree {
public:
    // Reads the state of the registry.
    int read(Registry registry, config::Settings settings) {
        return registry.count;
    }
};

// The chain: a call made on the result of another call.
class Chain {
public:
    // The chain of calls.
    int run(Registry registry) {
        return registry.next().read();
    }
};

// The type with the static member.
class Tally {
public:
    // The counter of the type.
    static int calls;

    // Counts one more.
    static int count(int amount) {
        calls = calls + amount;
        return calls;
    }

    virtual ~Tally() {}
};

// The reader of the data of the other package.
class Reader {
public:
    // Reads the rate of the settings and the budget of the other package.
    int read(config::Settings settings) {
        return settings.rate + config::budget;
    }
};

// A function at the scope of the module.
int helper(int amount) {
    return amount + 1;
}

}  // namespace core
