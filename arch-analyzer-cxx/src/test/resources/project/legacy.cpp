// A small C++ project used by the frontend tests.
//
// It deliberately has no #include, so that it parses without a C++ standard
// library being installed on the machine that runs the tests. It carries one
// smell of each kind that the C++ rule set knows about.

namespace legacy {

// A structure that only carries data: a data class.
struct Record {
    int id;
    double amount;
    char* label;
    bool active;
    int counter;
    double total;
};

// The base of a hierarchy.
class Base {
public:
    virtual int compute(int value) const;
    int helper() const;
protected:
    int state_;
};

// A subclass that keeps its own state and never touches the state of its base.
class Derived : public Base {
public:
    Derived();
    int compute(int value) const;
private:
    int other_;
};

// A class that does too much and reaches into other types too eagerly.
class Processor {
public:
    Processor();
    int run(int first, int second, int third, int fourth, int fifth, int sixth);
    void stepOne();
    void stepTwo();
    void stepThree();
    void stepFour();
    void stepFive();
    void stepSix();
    void stepSeven();
    void stepEight();
    void stepNine();
    void stepTen();
    void stepEleven();
    void stepTwelve();
private:
    int counter_;
    Record record_;
};

Base::Base() : state_(0) {}

int Base::compute(int value) const {
    return value + state_;
}

int Base::helper() const {
    return state_;
}

Derived::Derived() : other_(0) {}

int Derived::compute(int value) const {
    return value * 2;
}

Processor::Processor() : counter_(0) {}

void Processor::stepOne() {
    counter_ = counter_ + 1;
}

void Processor::stepTwo() {
    counter_ = counter_ + 1;
}

void Processor::stepThree() {
    counter_ = counter_ + 1;
}

void Processor::stepFour() {
    counter_ = counter_ + 1;
}

void Processor::stepFive() {
    counter_ = counter_ + 1;
}

void Processor::stepSix() {
    counter_ = counter_ + 1;
}

void Processor::stepSeven() {
    counter_ = counter_ + 1;
}

void Processor::stepEight() {
    counter_ = counter_ + 1;
}

void Processor::stepNine() {
    counter_ = counter_ + 1;
}

void Processor::stepTen() {
    counter_ = counter_ + 1;
}

void Processor::stepEleven() {
    counter_ = counter_ + 1;
}

void Processor::stepTwelve() {
    counter_ = counter_ + 1;
}

// A long function with deep nesting that reaches into the record.
int Processor::run(int first, int second, int third, int fourth, int fifth, int sixth) {
    int result = 0;
    if (first > 0) {
        if (second > 0) {
            if (third > 0) {
                if (fourth > 0) {
                    result = first + second;
                } else {
                    result = first - second;
                }
            } else {
                result = first * second;
            }
        } else {
            result = first / second;
        }
    } else {
        result = 0;
    }
    result = result + record_.id;
    result = result + record_.amount;
    result = result + record_.counter;
    result = result + record_.total;
    result = result + fifth;
    result = result + sixth;
    return result;
}

}  // namespace legacy
