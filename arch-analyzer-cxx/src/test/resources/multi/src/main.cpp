#include "shapes.h"
#include <cstdio>

double total(const Shape* s, const Point& p) {
    return s->area() + p.x + p.y;
}

int main() {
    Circle c(2.0);
    Point p{1.0, 2.0};
    std::printf("%f\n", total(&c, p));
    return 0;
}
