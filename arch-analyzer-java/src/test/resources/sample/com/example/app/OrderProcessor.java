package com.example.app;

import com.example.data.Customer;
import com.example.data.Order;
import com.example.data.Product;

/**
 * A method that is strongly envious of other classes' data.
 */
public class OrderProcessor {

    private int counter;

    public int totalOf(Customer customer, Order order, Product product) {
        int total = 0;
        total += customer.getBalance();
        total += customer.getPoints();
        total += customer.getTier();
        total += order.getTotal();
        total += order.getItems();
        total += order.getStatus().length();
        total += product.getPrice();
        total += product.getStock();
        total += product.getName().length();
        return total;
    }

    public int simple(Customer customer) {
        return customer.getBalance();
    }

    public int getCounter() {
        return counter;
    }
}
