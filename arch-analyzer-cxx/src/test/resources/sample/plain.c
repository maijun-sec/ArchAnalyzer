// A small C translation unit used by the frontend tests.
//
// C has no access levels: the members of a structure belong to the file
// that holds them, and the frontend reports them as package visible.

struct Plain {
    int x;
    int y;
};

int total(int x, int y) {
    return x + y;
}
