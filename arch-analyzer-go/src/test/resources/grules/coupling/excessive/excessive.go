package excessive


// TargetOne is the target number 1.
type TargetOne struct {
}

// One returns 1.
func (t *TargetOne) One() int {
	return 1
}

// TargetTwo is the target number 2.
type TargetTwo struct {
}

// One returns 2.
func (t *TargetTwo) One() int {
	return 2
}

// TargetThree is the target number 3.
type TargetThree struct {
}

// One returns 3.
func (t *TargetThree) One() int {
	return 3
}

// TargetFour is the target number 4.
type TargetFour struct {
}

// One returns 4.
func (t *TargetFour) One() int {
	return 4
}

// TargetFive is the target number 5.
type TargetFive struct {
}

// One returns 5.
func (t *TargetFive) One() int {
	return 5
}

// TargetSix is the target number 6.
type TargetSix struct {
}

// One returns 6.
func (t *TargetSix) One() int {
	return 6
}

// TargetSeven is the target number 7.
type TargetSeven struct {
}

// One returns 7.
func (t *TargetSeven) One() int {
	return 7
}

// TargetEight is the target number 8.
type TargetEight struct {
}

// One returns 8.
func (t *TargetEight) One() int {
	return 8
}

// TargetNine is the target number 9.
type TargetNine struct {
}

// One returns 9.
func (t *TargetNine) One() int {
	return 9
}

// TargetTen is the target number 10.
type TargetTen struct {
}

// One returns 10.
func (t *TargetTen) One() int {
	return 10
}

// TargetEleven is the target number 11.
type TargetEleven struct {
}

// One returns 11.
func (t *TargetEleven) One() int {
	return 11
}

// TargetTwelve is the target number 12.
type TargetTwelve struct {
}

// One returns 12.
func (t *TargetTwelve) One() int {
	return 12
}

// TargetThirteen is the target number 13.
type TargetThirteen struct {
}

// One returns 13.
func (t *TargetThirteen) One() int {
	return 13
}

// TargetFourteen is the target number 14.
type TargetFourteen struct {
}

// One returns 14.
func (t *TargetFourteen) One() int {
	return 14
}

// TargetFifteen is the target number 15.
type TargetFifteen struct {
}

// One returns 15.
func (t *TargetFifteen) One() int {
	return 15
}

// TargetSixteen is the target number 16.
type TargetSixteen struct {
}

// One returns 16.
func (t *TargetSixteen) One() int {
	return 16
}

// TargetSeventeen is the target number 17.
type TargetSeventeen struct {
}

// One returns 17.
func (t *TargetSeventeen) One() int {
	return 17
}

// TargetEighteen is the target number 18.
type TargetEighteen struct {
}

// One returns 18.
func (t *TargetEighteen) One() int {
	return 18
}

// TargetNineteen is the target number 19.
type TargetNineteen struct {
}

// One returns 19.
func (t *TargetNineteen) One() int {
	return 19
}

// TargetTwenty is the target number 20.
type TargetTwenty struct {
}

// One returns 20.
func (t *TargetTwenty) One() int {
	return 20
}

// TargetTwentyOne is the target number 21.
type TargetTwentyOne struct {
}

// One returns 21.
func (t *TargetTwentyOne) One() int {
	return 21
}

// Excessive is the excessively coupled type.
//
// It talks to twenty-one different types, and the coupling counts the type
// of the return value as well, so cbo = 22. The criterion of the rule is
// cbo > 20. The type is a schizophrenic class as well, because it owns no
// attribute and couples to more than ten types.
type Excessive struct {
}

// ToOne forwards to the target number 1.
func (e *Excessive) ToOne(target *TargetOne) int {
	return target.One()
}

// ToTwo forwards to the target number 2.
func (e *Excessive) ToTwo(target *TargetTwo) int {
	return target.One()
}

// ToThree forwards to the target number 3.
func (e *Excessive) ToThree(target *TargetThree) int {
	return target.One()
}

// ToFour forwards to the target number 4.
func (e *Excessive) ToFour(target *TargetFour) int {
	return target.One()
}

// ToFive forwards to the target number 5.
func (e *Excessive) ToFive(target *TargetFive) int {
	return target.One()
}

// ToSix forwards to the target number 6.
func (e *Excessive) ToSix(target *TargetSix) int {
	return target.One()
}

// ToSeven forwards to the target number 7.
func (e *Excessive) ToSeven(target *TargetSeven) int {
	return target.One()
}

// ToEight forwards to the target number 8.
func (e *Excessive) ToEight(target *TargetEight) int {
	return target.One()
}

// ToNine forwards to the target number 9.
func (e *Excessive) ToNine(target *TargetNine) int {
	return target.One()
}

// ToTen forwards to the target number 10.
func (e *Excessive) ToTen(target *TargetTen) int {
	return target.One()
}

// ToEleven forwards to the target number 11.
func (e *Excessive) ToEleven(target *TargetEleven) int {
	return target.One()
}

// ToTwelve forwards to the target number 12.
func (e *Excessive) ToTwelve(target *TargetTwelve) int {
	return target.One()
}

// ToThirteen forwards to the target number 13.
func (e *Excessive) ToThirteen(target *TargetThirteen) int {
	return target.One()
}

// ToFourteen forwards to the target number 14.
func (e *Excessive) ToFourteen(target *TargetFourteen) int {
	return target.One()
}

// ToFifteen forwards to the target number 15.
func (e *Excessive) ToFifteen(target *TargetFifteen) int {
	return target.One()
}

// ToSixteen forwards to the target number 16.
func (e *Excessive) ToSixteen(target *TargetSixteen) int {
	return target.One()
}

// ToSeventeen forwards to the target number 17.
func (e *Excessive) ToSeventeen(target *TargetSeventeen) int {
	return target.One()
}

// ToEighteen forwards to the target number 18.
func (e *Excessive) ToEighteen(target *TargetEighteen) int {
	return target.One()
}

// ToNineteen forwards to the target number 19.
func (e *Excessive) ToNineteen(target *TargetNineteen) int {
	return target.One()
}

// ToTwenty forwards to the target number 20.
func (e *Excessive) ToTwenty(target *TargetTwenty) int {
	return target.One()
}

// ToTwentyOne forwards to the target number 21.
func (e *Excessive) ToTwentyOne(target *TargetTwentyOne) int {
	return target.One()
}

// ExcessiveClient keeps the excessive type from being a speculative
// generality: it calls seventeen of the twenty-one members, so that four
// of them are left uncalled.
type ExcessiveClient struct {
}

// Use calls seventeen of the members.
func (e *ExcessiveClient) Use() int {
	excessive := &Excessive{}
	result := 0
	result = result + excessive.ToOne(&TargetOne{})
	result = result + excessive.ToTwo(&TargetTwo{})
	result = result + excessive.ToThree(&TargetThree{})
	result = result + excessive.ToFour(&TargetFour{})
	result = result + excessive.ToFive(&TargetFive{})
	result = result + excessive.ToSix(&TargetSix{})
	result = result + excessive.ToSeven(&TargetSeven{})
	result = result + excessive.ToEight(&TargetEight{})
	result = result + excessive.ToNine(&TargetNine{})
	result = result + excessive.ToTen(&TargetTen{})
	result = result + excessive.ToEleven(&TargetEleven{})
	result = result + excessive.ToTwelve(&TargetTwelve{})
	result = result + excessive.ToThirteen(&TargetThirteen{})
	result = result + excessive.ToFourteen(&TargetFourteen{})
	result = result + excessive.ToFifteen(&TargetFifteen{})
	result = result + excessive.ToSixteen(&TargetSixteen{})
	result = result + excessive.ToSeventeen(&TargetSeventeen{})
	return result
}
