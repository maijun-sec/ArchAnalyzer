package shop

// The sample of the ground truth of the measures.
//
// Every number of this file can be counted by hand, and the test of the
// measures compares the numbers of the tool with them. The file is small on
// purpose: a value that cannot be checked with a pencil is a value that
// cannot be trusted.

type Shop struct {

    // A public attribute: it is visible to everyone.
    Open int

    // A private attribute: it is visible to the package alone.
    closed int
}

type Goods struct {

    // The number of the goods.
    Count int

    // The weight of the goods.
    Weight int

    // The price of the goods.
    Price int
}

// NewShop builds a shop.
//
// Go has no constructors, but the convention of naming them NewXxx is
// followed everywhere, so the core treats this one as the constructor of
// the shop.
func NewShop() *Shop {
    return &Shop{}
}

// Price reads the state of the shop and adds the price of the goods.
//
// The complexity is three: the method has two decisions, so the complexity
// is one plus two. The nesting is two, because the second decision sits
// inside the first one.
func (s *Shop) Price(goods *Goods, limit int) int {
    result := s.Open
    if goods.Count > limit {
        if goods.Weight > 0 {
            result = result + goods.Price
        } else {
            result = result - 1
        }
    } else {
        result = 0
    }
    return result
}

// Count counts one more.
//
// The complexity is one and the nesting is zero: there is no decision in
// the body.
func (s *Shop) Count() {
    s.closed = s.closed + 1
}

// ReadOpen reads the public attribute of the shop.
//
// The method does nothing but read the state of its own class, so it is an
// accessor. Go has no getters, so the decision is made on the body of the
// method and not on its name.
func (s *Shop) ReadOpen() int {
    return s.Open
}
