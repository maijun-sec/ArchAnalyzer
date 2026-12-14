package chain

// Counter counts things.
type Counter struct {
	total int
}

// Report is what a counter tells about itself.
type Report struct {
	head string
	tail string
}

// MakeReport builds a report of a counter.
func MakeReport(c Counter) Report {
	return Report{head: "r", tail: "t"}
}

// Head reads the head of the report.
func (r Report) Head() string {
	return r.head
}

// UseChain reads a field through the result of a call.
func UseChain(c Counter) string {
	direct := MakeReport(c).head
	r := MakeReport(c)
	viaLocal := r.tail
	return direct + viaLocal
}
