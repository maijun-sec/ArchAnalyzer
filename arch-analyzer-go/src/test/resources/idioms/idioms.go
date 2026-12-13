package idioms

// Counter counts things.
type Counter struct {
	total int
	step  int
}

// Add counts n more.
func (c *Counter) Add(n int) int {
	c.total = c.total + n
	return c.total
}

// Step counts one step.
func (c *Counter) Step() int {
	return c.total
}

// Tally is what a counter can do.
type Tally interface {
	Add(n int) int
}

// Doubler doubles what the counter counted. It embeds the counter, so it
// offers the methods of the counter as its own.
type Doubler struct {
	Counter
	factor int
}

// Doubled returns the doubled total of the counter.
func (d *Doubler) Doubled() int {
	return d.Add(d.factor)
}

// Total returns the total of the counter that the doubler embeds.
func (d *Doubler) Total() int {
	return d.total
}

// Greeter greets with a word.
type Greeter interface {
	Greet() string
}

// Hello greets with the word it carries.
type Hello struct {
	word string
}

// Greet greets with the word.
func (h *Hello) Greet() string {
	return h.word
}

// TotalOf adds to a counter that was built on the spot.
func TotalOf() int {
	c := &Counter{}
	c.total = c.total + 2
	return c.total
}

// TotalOfNew does the same with a counter that new built.
func TotalOfNew() int {
	c := new(Counter)
	c.total = c.total + 2
	return c.total
}

// AddTo adds to a counter that was built on the spot.
func AddTo() int {
	c := &Counter{}
	return c.Add(2)
}
