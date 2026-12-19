package schizo


// HelperOne is the helper number 1.
type HelperOne struct {
}

// One returns 1.
func (h *HelperOne) One() int {
	return 1
}

// HelperTwo is the helper number 2.
type HelperTwo struct {
}

// One returns 2.
func (h *HelperTwo) One() int {
	return 2
}

// HelperThree is the helper number 3.
type HelperThree struct {
}

// One returns 3.
func (h *HelperThree) One() int {
	return 3
}

// HelperFour is the helper number 4.
type HelperFour struct {
}

// One returns 4.
func (h *HelperFour) One() int {
	return 4
}

// HelperFive is the helper number 5.
type HelperFive struct {
}

// One returns 5.
func (h *HelperFive) One() int {
	return 5
}

// HelperSix is the helper number 6.
type HelperSix struct {
}

// One returns 6.
func (h *HelperSix) One() int {
	return 6
}

// HelperSeven is the helper number 7.
type HelperSeven struct {
}

// One returns 7.
func (h *HelperSeven) One() int {
	return 7
}

// HelperEight is the helper number 8.
type HelperEight struct {
}

// One returns 8.
func (h *HelperEight) One() int {
	return 8
}

// HelperNine is the helper number 9.
type HelperNine struct {
}

// One returns 9.
func (h *HelperNine) One() int {
	return 9
}

// HelperTen is the helper number 10.
type HelperTen struct {
}

// One returns 10.
func (h *HelperTen) One() int {
	return 10
}

// HelperEleven is the helper number 11.
type HelperEleven struct {
}

// One returns 11.
func (h *HelperEleven) One() int {
	return 11
}

// Schizophrenic is the schizophrenic type.
//
// It talks to eleven different types, and the coupling counts the type of
// the return value as well, so cbo = 12, and it owns no attribute of its
// own: tcc = 0. It fulfils two contracts, and three client types use it.
// The criterion of the rule is tcc < 0.2 and nif > 1 and
// client_classes > 2.
type Schizophrenic struct {
}

// ToOne forwards to the helper number 1.
func (s *Schizophrenic) ToOne(helper *HelperOne) int {
	return helper.One()
}

// ToTwo forwards to the helper number 2.
func (s *Schizophrenic) ToTwo(helper *HelperTwo) int {
	return helper.One()
}

// ToThree forwards to the helper number 3.
func (s *Schizophrenic) ToThree(helper *HelperThree) int {
	return helper.One()
}

// ToFour forwards to the helper number 4.
func (s *Schizophrenic) ToFour(helper *HelperFour) int {
	return helper.One()
}

// ToFive forwards to the helper number 5.
func (s *Schizophrenic) ToFive(helper *HelperFive) int {
	return helper.One()
}

// ToSix forwards to the helper number 6.
func (s *Schizophrenic) ToSix(helper *HelperSix) int {
	return helper.One()
}

// ToSeven forwards to the helper number 7.
func (s *Schizophrenic) ToSeven(helper *HelperSeven) int {
	return helper.One()
}

// ToEight forwards to the helper number 8.
func (s *Schizophrenic) ToEight(helper *HelperEight) int {
	return helper.One()
}

// ToNine forwards to the helper number 9.
func (s *Schizophrenic) ToNine(helper *HelperNine) int {
	return helper.One()
}

// ToTen forwards to the helper number 10.
func (s *Schizophrenic) ToTen(helper *HelperTen) int {
	return helper.One()
}

// ToEleven forwards to the helper number 11.
func (s *Schizophrenic) ToEleven(helper *HelperEleven) int {
	return helper.One()
}

// ContractOne forwards the work to the helper number 1, as the first
// contract promises.
func (s *Schizophrenic) ContractOne(helper *HelperOne) int {
	return helper.One()
}

// ContractTwo forwards the work to the helper number 2, as the second
// contract promises.
func (s *Schizophrenic) ContractTwo(helper *HelperTwo) int {
	return helper.One()
}

// SchizoClient keeps the schizophrenic type from being a speculative
// generality: it calls seven of the eleven members, so that four of them
// are left uncalled.
type SchizoClient struct {
}

// Use calls seven of the members.
func (s *SchizoClient) Use() int {
	schizophrenic := &Schizophrenic{}
	result := 0
	result = result + schizophrenic.ToOne(&HelperOne{})
	result = result + schizophrenic.ToTwo(&HelperTwo{})
	result = result + schizophrenic.ToThree(&HelperThree{})
	result = result + schizophrenic.ToFour(&HelperFour{})
	result = result + schizophrenic.ToFive(&HelperFive{})
	result = result + schizophrenic.ToSix(&HelperSix{})
	result = result + schizophrenic.ToSeven(&HelperSeven{})
	return result
}
