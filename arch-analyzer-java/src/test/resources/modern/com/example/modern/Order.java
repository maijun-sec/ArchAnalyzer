package com.example.modern;

/**
 * An order, with a nested type, a switch expression and an object that is
 * created and never named again.
 */
public class Order {

    private final Customer customer;
    private final String status;

    public Order(Customer customer, String status) {
        this.customer = customer;
        this.status = status;
    }

    public String label() {
        return customer.getName() + "/" + status;
    }

    /** A counter that lives inside the order. */
    public static class Nested {

        private int counter;

        public int bump(int by) {
            counter = counter + by;
            return counter;
        }
    }

    public int weight(String kind) {
        return switch (kind) {
            case "book" -> 1;
            case "other" -> 2;
            default -> 0;
        };
    }

    public Customer fresh() {
        Customer customer = new Customer("new");
        return customer;
    }
}
