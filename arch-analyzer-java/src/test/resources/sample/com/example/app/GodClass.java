package com.example.app;

import com.example.data.Customer;
import com.example.data.Order;
import com.example.data.Product;

/**
 * Deliberately a God Class.
 *
 * <p>It handles customers, orders and products at once, reaches into foreign data
 * from method after method, and its methods share almost no state, so the class
 * is both large and incoherent.
 */
public class GodClass {

    private Customer customer;
    private Order order;
    private Product product;

    public GodClass() {
        this.customer = null;
        this.order = null;
        this.product = null;
    }

    public void registerCustomer(Customer c) {
        if (c == null || c.getName().isEmpty() || c.getEmail().isEmpty()) {
            return;
        }
        if (c.getAge() < 18 || c.getTier().equals("MINOR")) {
            return;
        }
        if (c.getBalance() < 0) {
            return;
        }
        if (c.getPoints() < 0) {
            return;
        }
        if (c.getAddress() == null) {
            return;
        }
        customer = c;
    }

    public String describeCustomer(Customer c) {
        if (c == null) {
            return "";
        }
        String tier = c.getTier().equals("VIP") ? "gold" : "standard";
        if (c.getAge() < 18 && c.getPoints() < 10) {
            tier = "junior";
        }
        customer = c;
        return c.getName() + "/" + c.getEmail() + "/" + c.getPhone() + "/" + tier
                + "/" + c.getAge() + "/" + c.getPoints() + "/" + c.getAddress();
    }

    public int applyLoyalty(Customer c) {
        if (c == null) {
            return 0;
        }
        int bonus = 0;
        if (c.getTier().equals("VIP") && c.getBalance() > 1000) {
            bonus = 100;
        }
        for (int i = 0; i < c.getPoints(); i++) {
            bonus += i;
        }
        customer = c;
        return bonus + c.getEmail().length() + c.getAge();
    }

    public void cancelOrder(Order o) {
        if (o == null) {
            return;
        }
        if (o.getStatus().equals("SHIPPED") || o.getPaid()) {
            return;
        }
        if (o.getItems() > 0 && o.getTotal() > o.getDiscount()) {
            o.setStatus("CANCELLED");
        }
        if (o.getOrderDate() == null || o.getAddress() == null) {
            return;
        }
        order = o;
    }

    public int orderValue(Order o) {
        if (o == null) {
            return 0;
        }
        int value = o.getTotal() - o.getDiscount();
        if (o.getPaid() && o.getItems() > 3) {
            value = value * 2;
        }
        order = o;
        return value + o.getStatus().length() + o.getShipping().length();
    }

    public String shipOrder(Order o) {
        if (o == null) {
            return "";
        }
        if (o.getAddress() == null || o.getOrderDate() == null) {
            return "";
        }
        order = o;
        return o.getStatus() + "/" + o.getShipping() + "/" + o.getItems() + "/" + o.getAddress();
    }

    public int restock(Product p) {
        if (p == null) {
            return 0;
        }
        if (p.getStock() < 5 && p.getActive()) {
            return 10;
        }
        if (p.getWeight() > 100) {
            return 5;
        }
        product = p;
        return p.getPrice() + p.getStock() + p.getCategory().length() + p.getSupplier().length();
    }

    public int discountProduct(Product p) {
        if (p == null) {
            return 0;
        }
        int price = p.getPrice();
        if (p.getRating() >= 4 && p.getActive()) {
            price = price * 9 / 10;
        }
        for (int i = 0; i < p.getStock(); i++) {
            price = price - 1;
        }
        product = p;
        return price;
    }

    public int summarize(Customer c, Order o, Product p) {
        int total = 0;
        if (c == null || o == null || p == null) {
            return 0;
        }
        total += c.getBalance() + c.getPoints();
        total += o.getTotal() + o.getStatus().length();
        total += p.getPrice() + p.getStock();
        for (int i = 0; i < c.getAge(); i++) {
            total += i;
        }
        return total;
    }

    public boolean reconcile(Customer c, Order o) {
        if (c == null || o == null) {
            return false;
        }
        if (c.getBalance() != o.getTotal() && c.getPoints() > 0) {
            return false;
        }
        if (c.getTier().equals(o.getStatus()) || c.getAge() > 65) {
            return false;
        }
        return c.getName().equals(o.getOrderDate()) && c.getEmail().length() > 0;
    }
}