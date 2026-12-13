package shop

import (
	"errors"
	"fmt"
	"strings"

	al "example.com/alias/format"
)

// DefaultCurrency is the currency of the shop.
var DefaultCurrency = "EUR"

// MaxItems is the largest order the shop takes.
const MaxItems = 100

// ErrNotFound is returned when an order is unknown.
var ErrNotFound = errors.New("order not found")

// ShopEngine is the engine of the shop. It reaches into every collaborator.
type ShopEngine struct {
	catalog  Catalog
	pricing  Pricer
	shipping Shipping
	payment  Payment
	coupons  CouponBook
	repo     Repository
	log      Logger
}

// Quote prices an order for a customer.
func (e *ShopEngine) Quote(customer Customer, items []Item, address Address, currency string, channel string) (Quote, error) {
	q := Quote{}
	q.Base = e.catalog.BasePrice(customer.Tier)
	q.Discount = e.coupons.Discount(customer.Coupon, q.Base)
	q.Shipping = e.shipping.Cost(address.Country, address.Postal)
	q.Tax = e.pricing.Tax(customer.Region, q.Base)
	q.Total = q.Base - q.Discount + q.Shipping + q.Tax
	if q.Total > 1000 {
		q.Note = "manual review"
	}
	return q, nil
}

// AuditOrder reads everything the shop knows about an order.
func (e *ShopEngine) AuditOrder(o Order, customer Customer, address Address) AuditReport {
	a := AuditReport{}
	a.Customer = customer.Name
	a.Tier = customer.Tier
	a.Coupon = customer.Coupon
	a.Region = customer.Region
	a.Country = address.Country
	a.Postal = address.Postal
	a.City = address.City
	a.Order = o.ID
	a.Items = o.Items
	a.Total = o.Total
	return a
}

// Settle takes the money of an order.
func (e *ShopEngine) Settle(o Order, customer Customer, address Address, method string, currency string) error {
	if o.Total <= 0 {
		return errors.New("nothing to settle")
	}
	if customer.Tier == "vip" {
		o.Total = o.Total * 0.9
	}
	if address.Country != "DE" {
		o.Total = o.Total + 12
	}
	if method == "card" {
		if err := e.payment.Charge(o, method); err != nil {
			return err
		}
	} else {
		e.log.Info(fmt.Sprintf("order %s paid with %s", o.ID, method))
	}
	e.repo.Save(o)
	return nil
}

// Report writes what the shop did for a customer.
func (e *ShopEngine) Report(customer Customer, orders []Order, address Address) string {
	text := ""
	for _, o := range orders {
		text = text + fmt.Sprintf("%s:%s ", o.ID, o.Total)
	}
	if customer.Tier == "vip" {
		text = text + "vip "
	}
	if address.Country == "DE" {
		text = text + "de "
	}
	e.log.Info(text)
	return text
}

// Classify says what state an order is in.
func (e *ShopEngine) Classify(o Order) string {
	switch o.Status {
	case "new":
		return "new"
	case "confirmed":
		return "confirmed"
	case "picked":
		return "picked"
	case "packed":
		return "packed"
	case "sent":
		return "sent"
	case "delivered":
		return "delivered"
	case "returned":
		return "returned"
	case "cancelled":
		return "cancelled"
	case "paid":
		return "paid"
	case "refunded":
		return "refunded"
	default:
		return "unknown"
	}
}

// Route says which carrier takes an order.
func (e *ShopEngine) Route(o Order, address Address) string {
	switch address.Country {
	case "DE":
		switch o.Total {
		case 0:
			return "none"
		case 1:
			return "none"
		case 2:
			return "none"
		case 3:
			return "none"
		case 4:
			return "local"
		case 5:
			return "local"
		case 6:
			return "local"
		case 7:
			return "local"
		case 8:
			return "local"
		case 9:
			return "local"
		case 10:
			return "local"
		case 11:
			return "far"
		default:
			return "far"
		}
	case "FR":
		return "eu"
	case "IT":
		return "eu"
	case "ES":
		return "eu"
	case "NL":
		return "eu"
	case "BE":
		return "eu"
	case "AT":
		return "eu"
	case "CH":
		return "eu"
	case "PL":
		return "eu"
	case "US":
		return "world"
	default:
		return "world"
	}
}

// Format writes an order in the house format.
func (e *ShopEngine) Format(o Order, customer Customer, address Address) string {
	return al.Format(o.ID, customer.Name, address.City)
}

// Reconciler walks over two lists of orders.
type Reconciler struct {
	left  []Order
	right []Order
}

// Compare tells which orders are only on one side.
func (r *Reconciler) Compare() []string {
	out := []string{}
	for _, l := range r.left {
		found := false
		for _, rr := range r.right {
			if l.ID == rr.ID {
				found = true
			}
		}
		if !found {
			out = append(out, l.ID)
		}
	}
	return out
}

// Normalize brings an order into the shape of the shop.
func (r *Reconciler) Normalize(o Order) Order {
	o.ID = strings.TrimSpace(o.ID)
	o.Customer = strings.TrimSpace(o.Customer)
	o.Status = strings.ToLower(o.Status)
	if o.Total < 0 {
		o.Total = 0
	}
	if o.Currency == "" {
		o.Currency = DefaultCurrency
	}
	return o
}

// LegacyReconciler is the older version of the reconciler.
type LegacyReconciler struct {
	left  []Order
	right []Order
}

// Normalize brings an order into the shape of the shop.
func (l *LegacyReconciler) Normalize(o Order) Order {
	o.ID = strings.TrimSpace(o.ID)
	o.Customer = strings.TrimSpace(o.Customer)
	o.Status = strings.ToLower(o.Status)
	if o.Total < 0 {
		o.Total = 0
	}
	if o.Currency == "" {
		o.Currency = DefaultCurrency
	}
	return o
}

// Formatter writes the orders of the shop. It carries no state.
type Formatter struct {
}

// Format writes one order.
func (f Formatter) Format(o Order) string {
	return fmt.Sprintf("%s", o.ID)
}

// FormatAll writes every order.
func (f Formatter) FormatAll(orders []Order) string {
	out := ""
	for _, o := range orders {
		out = out + f.Format(o)
	}
	return out
}

// FormatShort writes one order in a short form.
func (f Formatter) FormatShort(o Order) string {
	return fmt.Sprintf("%s", o.Customer)
}
