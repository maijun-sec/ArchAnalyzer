// A small C++ translation unit used by the frontend tests.
// It deliberately has no #include, so that it parses without a C++ standard
// library being installed on the machine that runs the tests.

namespace demo {

class Greeter {
public:
    explicit Greeter(const char* name);
    const char* greet() const;
    void setName(const char* name);
    // A member that returns a type of the project.
    Greeter copy() const;
private:
    const char* name_;
    // A member of the private section of the class.
    int greetings() const;
};

Greeter::Greeter(const char* name) : name_(name) {}

const char* Greeter::greet() const {
    if (name_ == 0) {
        return "hello";
    }
    return name_;
}

void Greeter::setName(const char* name) {
    name_ = name;
}

Greeter Greeter::copy() const {
    return *this;
}

int Greeter::greetings() const {
    return 1;
}

}  // namespace demo
