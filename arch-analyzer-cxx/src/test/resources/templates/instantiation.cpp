// The instantiations of a template: the code that uses a template with
// concrete arguments.
//
// A template whose body the parser keeps to itself until the template is
// instantiated. The frontend asks the parser for the instantiation that the
// code names, so that the statements of the body, the calls it makes and
// the state it reads enter the model.
template <typename T>
class Accumulator {
public:
    explicit Accumulator(T start) : total_(start) {}

    T add(T value) {
        if (total_ > value) {
            total_ = bump(total_);
        }
        return total_;
    }

    T bump(T value) {
        return value + value;
    }

    T total() const { return total_; }

private:
    T total_;
};

// The use of the template: the instantiation names the template.
Accumulator<int> accumulator(0);

// A template that the file instantiates itself. The parser gives the body
// of such a template right away.
template <typename T>
class Counter {
public:
    explicit Counter(T start) : value_(start) {}

    T step(T amount) {
        value_ = value_ + amount;
        return value_;
    }

private:
    T value_;
};

template class Counter<long>;