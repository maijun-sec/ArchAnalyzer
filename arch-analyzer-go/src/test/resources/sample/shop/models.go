package shop

import (
	"fmt"
	"strings"
	"time"
)

// Order is one order of the shop.
type Order struct {
	ID       string
	Customer string
	Items    []Item
	Total    float64
	Paid     bool
	Status   string
	Currency string
	Created  time.Time
}

// Item is one line of an order.
type Item struct {
	SKU   string
	Price float64
	Qty   int
}

// Customer is one customer of the shop.
type Customer struct {
	Name   string
	Tier   string
	Coupon string
	Region string
}

// Address is where an order is delivered.
type Address struct {
	Country string
	Postal  string
	City    string
}

// Quote is what an order costs.
type Quote struct {
	Base     float64
	Discount float64
	Shipping float64
	Tax      float64
	Total    float64
	Note     string
}

// AuditReport holds what the shop knows about an order.
type AuditReport struct {
	Customer string
	Tier     string
	Coupon   string
	Region   string
	Country  string
	Postal   string
	City     string
	Order    string
	Items    []Item
	Total    float64
}

// Pricer knows the price of an order.
type Pricer interface {
	PriceOf(o Order) float64
	Tax(region string, base float64) float64
}

// Reader reads an order by its identifier.
type Reader interface {
	Read(id string) (Order, error)
}

// StockReader reads orders and prices them.
type StockReader interface {
	Reader
	Pricer
}

// FullReader is a reader of a reader of a reader.
type FullReader interface {
	StockReader
}

// Legacy only forwards another interface.
type Legacy interface {
	Reader
}

// Audit is an interface that nobody uses.
type Audit interface {
	Record(event string)
}

// Logger writes what happens.
type Logger interface {
	Info(message string)
}

// Catalog knows the prices of the shop.
type Catalog interface {
	BasePrice(tier string) float64
}

// Shipping knows what the delivery costs.
type Shipping interface {
	Cost(country string, postal string) float64
}

// Payment takes the money.
type Payment interface {
	Charge(o Order, method string) error
}

// CouponBook knows the coupons of the shop.
type CouponBook interface {
	Discount(code string, base float64) float64
}

// Repository keeps the orders of the shop.
type Repository struct {
	orders map[string]Order
}

// NewRepository builds an empty repository.
func NewRepository() *Repository {
	return &Repository{orders: map[string]Order{}}
}

// Save keeps an order.
func (r *Repository) Save(o Order) {
	r.orders[o.ID] = o
}

// Find reads an order.
func (r *Repository) Find(id string) (Order, error) {
	o, ok := r.orders[id]
	if !ok {
		return Order{}, ErrNotFound
	}
	return o, nil
}

// Describe writes a line about an order.
func Describe(o Order) string {
	return fmt.Sprintf("order %s of %s with %d items", o.ID, o.Customer, len(o.Items))
}

// Slug turns the name of a customer into a slug.
func Slug(name string) string {
	return strings.ToLower(strings.Replace(name, " ", "-", -1))
}
