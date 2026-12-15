#pragma once

// The chain of the levels.
//
//
// The depth of a type is the length of the longest path from the type to
// a root of the inheritance tree, so a type without a parent has a depth
// of one. Level6 therefore has a depth of seven and Level7 a depth of
// eight, and the criterion of the rule is dit > 6.
//
// The levels add no member of their own, so none of them takes the
// behaviour of its parent over and the criterion of the tradition breaker
// does not hold either.

class Level0 {
};

class Level1 : public Level0 {
};

class Level2 : public Level1 {
};

class Level3 : public Level2 {
};

class Level4 : public Level3 {
};

class Level5 : public Level4 {
};

class Level6 : public Level5 {
};

class Level7 : public Level6 {
};
