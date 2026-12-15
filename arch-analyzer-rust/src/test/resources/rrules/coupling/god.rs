use crate::capsules::Fifth;
use crate::capsules::First;
use crate::capsules::Fourth;
use crate::capsules::Second;
use crate::capsules::Third;

// The god class reads the attributes of five unrelated types in every member.
//
// It reads ten attributes of five unrelated types in every one of its
// seventeen members, and it owns no attribute of its own: afd = 10 and
// tcc = 0. Every member decides three times, so the weighted count of the
// methods is sixty-eight. The criterion of the god class is
// wmc >= 47 and afd > 5 and tcc < 0.333, and the criterion of the god
// class of inFusion is woc > 65 and tcc < 0.333 and cpfd >= 3; the
// capsules live in another module, so cpfd = 5.

/// The type that reads the attributes of five unrelated types in every
/// member.
pub struct GodClass;

impl GodClass {

    /// Reads the ten attributes of the five capsules.
    pub fn member1(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member2(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member3(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member4(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member5(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member6(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member7(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member8(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member9(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member10(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member11(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member12(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member13(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member14(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member15(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member16(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }

    /// Reads the ten attributes of the five capsules.
    pub fn member17(&self, first: &First, second: &Second, third: &Third, fourth: &Fourth, fifth: &Fifth) -> i32 {
        let mut result = first.one + first.two
            + second.one + second.two
            + third.one + third.two
            + fourth.one + fourth.two
            + fifth.one + fifth.two;
        if result > 0 {
            result = result + 1;
        }
        if result > 1 {
            result = result + 1;
        }
        if result > 2 {
            result = result + 1;
        }
        result
    }
}
