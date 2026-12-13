package com.example.data;

import com.example.app.OrderProcessor;

/**
 * Creates the cycle: the data package calls back into the app package.
 */
public class CustomerImporter {

    public int importAll(Customer customer, Order order) {
        OrderProcessor processor = new OrderProcessor();
        return processor.totalOf(customer, order, null);
    }
}
