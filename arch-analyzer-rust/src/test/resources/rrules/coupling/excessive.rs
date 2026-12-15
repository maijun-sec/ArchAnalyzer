// The excessively coupled type talks to twenty-one different types.
//
// The coupling counts the type that calls it as well, so cbo = 22. The
// criterion of the rule is cbo > 20. The type is a schizophrenic class as
// well, because it owns no attribute and couples to more than ten types.


/// The target number 1 of the excessively coupled type.
pub struct TargetOne;

impl TargetOne {
    /// Returns 1.
    pub fn one(&self) -> i32 {
        1
    }
}

/// The target number 2 of the excessively coupled type.
pub struct TargetTwo;

impl TargetTwo {
    /// Returns 2.
    pub fn one(&self) -> i32 {
        2
    }
}

/// The target number 3 of the excessively coupled type.
pub struct TargetThree;

impl TargetThree {
    /// Returns 3.
    pub fn one(&self) -> i32 {
        3
    }
}

/// The target number 4 of the excessively coupled type.
pub struct TargetFour;

impl TargetFour {
    /// Returns 4.
    pub fn one(&self) -> i32 {
        4
    }
}

/// The target number 5 of the excessively coupled type.
pub struct TargetFive;

impl TargetFive {
    /// Returns 5.
    pub fn one(&self) -> i32 {
        5
    }
}

/// The target number 6 of the excessively coupled type.
pub struct TargetSix;

impl TargetSix {
    /// Returns 6.
    pub fn one(&self) -> i32 {
        6
    }
}

/// The target number 7 of the excessively coupled type.
pub struct TargetSeven;

impl TargetSeven {
    /// Returns 7.
    pub fn one(&self) -> i32 {
        7
    }
}

/// The target number 8 of the excessively coupled type.
pub struct TargetEight;

impl TargetEight {
    /// Returns 8.
    pub fn one(&self) -> i32 {
        8
    }
}

/// The target number 9 of the excessively coupled type.
pub struct TargetNine;

impl TargetNine {
    /// Returns 9.
    pub fn one(&self) -> i32 {
        9
    }
}

/// The target number 10 of the excessively coupled type.
pub struct TargetTen;

impl TargetTen {
    /// Returns 10.
    pub fn one(&self) -> i32 {
        10
    }
}

/// The target number 11 of the excessively coupled type.
pub struct TargetEleven;

impl TargetEleven {
    /// Returns 11.
    pub fn one(&self) -> i32 {
        11
    }
}

/// The target number 12 of the excessively coupled type.
pub struct TargetTwelve;

impl TargetTwelve {
    /// Returns 12.
    pub fn one(&self) -> i32 {
        12
    }
}

/// The target number 13 of the excessively coupled type.
pub struct TargetThirteen;

impl TargetThirteen {
    /// Returns 13.
    pub fn one(&self) -> i32 {
        13
    }
}

/// The target number 14 of the excessively coupled type.
pub struct TargetFourteen;

impl TargetFourteen {
    /// Returns 14.
    pub fn one(&self) -> i32 {
        14
    }
}

/// The target number 15 of the excessively coupled type.
pub struct TargetFifteen;

impl TargetFifteen {
    /// Returns 15.
    pub fn one(&self) -> i32 {
        15
    }
}

/// The target number 16 of the excessively coupled type.
pub struct TargetSixteen;

impl TargetSixteen {
    /// Returns 16.
    pub fn one(&self) -> i32 {
        16
    }
}

/// The target number 17 of the excessively coupled type.
pub struct TargetSeventeen;

impl TargetSeventeen {
    /// Returns 17.
    pub fn one(&self) -> i32 {
        17
    }
}

/// The target number 18 of the excessively coupled type.
pub struct TargetEighteen;

impl TargetEighteen {
    /// Returns 18.
    pub fn one(&self) -> i32 {
        18
    }
}

/// The target number 19 of the excessively coupled type.
pub struct TargetNineteen;

impl TargetNineteen {
    /// Returns 19.
    pub fn one(&self) -> i32 {
        19
    }
}

/// The target number 20 of the excessively coupled type.
pub struct TargetTwenty;

impl TargetTwenty {
    /// Returns 20.
    pub fn one(&self) -> i32 {
        20
    }
}

/// The target number 21 of the excessively coupled type.
pub struct TargetTwentyOne;

impl TargetTwentyOne {
    /// Returns 21.
    pub fn one(&self) -> i32 {
        21
    }
}

/// The excessively coupled type.
pub struct Excessive;

impl Excessive {

    /// Forwards to the target number 1.
    pub fn to_one(&self, target: &TargetOne) -> i32 {
        target.one()
    }

    /// Forwards to the target number 2.
    pub fn to_two(&self, target: &TargetTwo) -> i32 {
        target.one()
    }

    /// Forwards to the target number 3.
    pub fn to_three(&self, target: &TargetThree) -> i32 {
        target.one()
    }

    /// Forwards to the target number 4.
    pub fn to_four(&self, target: &TargetFour) -> i32 {
        target.one()
    }

    /// Forwards to the target number 5.
    pub fn to_five(&self, target: &TargetFive) -> i32 {
        target.one()
    }

    /// Forwards to the target number 6.
    pub fn to_six(&self, target: &TargetSix) -> i32 {
        target.one()
    }

    /// Forwards to the target number 7.
    pub fn to_seven(&self, target: &TargetSeven) -> i32 {
        target.one()
    }

    /// Forwards to the target number 8.
    pub fn to_eight(&self, target: &TargetEight) -> i32 {
        target.one()
    }

    /// Forwards to the target number 9.
    pub fn to_nine(&self, target: &TargetNine) -> i32 {
        target.one()
    }

    /// Forwards to the target number 10.
    pub fn to_ten(&self, target: &TargetTen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 11.
    pub fn to_eleven(&self, target: &TargetEleven) -> i32 {
        target.one()
    }

    /// Forwards to the target number 12.
    pub fn to_twelve(&self, target: &TargetTwelve) -> i32 {
        target.one()
    }

    /// Forwards to the target number 13.
    pub fn to_thirteen(&self, target: &TargetThirteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 14.
    pub fn to_fourteen(&self, target: &TargetFourteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 15.
    pub fn to_fifteen(&self, target: &TargetFifteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 16.
    pub fn to_sixteen(&self, target: &TargetSixteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 17.
    pub fn to_seventeen(&self, target: &TargetSeventeen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 18.
    pub fn to_eighteen(&self, target: &TargetEighteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 19.
    pub fn to_nineteen(&self, target: &TargetNineteen) -> i32 {
        target.one()
    }

    /// Forwards to the target number 20.
    pub fn to_twenty(&self, target: &TargetTwenty) -> i32 {
        target.one()
    }

    /// Forwards to the target number 21.
    pub fn to_twentyone(&self, target: &TargetTwentyOne) -> i32 {
        target.one()
    }
}

/// The client that keeps the excessively coupled type from being a
/// speculative generality: it calls seventeen of the twenty-one members, so
/// that four of them are left uncalled.
pub struct ExcessiveClient;

impl ExcessiveClient {
    /// Calls seventeen of the members.
    pub fn call(&self, excessive: &Excessive) -> i32 {
        let mut result = 0;
        result = result + excessive.to_one(&TargetOne);
        result = result + excessive.to_two(&TargetTwo);
        result = result + excessive.to_three(&TargetThree);
        result = result + excessive.to_four(&TargetFour);
        result = result + excessive.to_five(&TargetFive);
        result = result + excessive.to_six(&TargetSix);
        result = result + excessive.to_seven(&TargetSeven);
        result = result + excessive.to_eight(&TargetEight);
        result = result + excessive.to_nine(&TargetNine);
        result = result + excessive.to_ten(&TargetTen);
        result = result + excessive.to_eleven(&TargetEleven);
        result = result + excessive.to_twelve(&TargetTwelve);
        result = result + excessive.to_thirteen(&TargetThirteen);
        result = result + excessive.to_fourteen(&TargetFourteen);
        result = result + excessive.to_fifteen(&TargetFifteen);
        result = result + excessive.to_sixteen(&TargetSixteen);
        result = result + excessive.to_seventeen(&TargetSeventeen);
        result
    }
}
