#include "shapes.h"

double Shape::area() const {
    return 0.0;
}

Circle::Circle(double radius) : radius_(radius) {
    name_ = "circle";
}

double Circle::area() const {
    return 3.14159 * radius_ * radius_;
}
