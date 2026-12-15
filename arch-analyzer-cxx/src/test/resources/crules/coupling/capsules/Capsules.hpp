#pragma once

// The five capsules the god class reads its data from.
//
//
// Every capsule offers two attributes and every one of them is public, so
// that the god class can reach them directly.
//
// The package holds no abstraction of its own and one package depends on
// it, so it breaks the stable abstraction principle.

class First {
public:
    int one;
    int two;
};

class Second {
public:
    int one;
    int two;
};

class Third {
public:
    int one;
    int two;
};

class Fourth {
public:
    int one;
    int two;
};

class Fifth {
public:
    int one;
    int two;
};
