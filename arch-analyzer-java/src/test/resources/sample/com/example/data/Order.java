package com.example.data;

/** A data class holding order state. */
public class Order {

    private String status;
    private int total;
    private int items;
    private String orderDate;
    private String address;
    private String shipping;
    private int discount;
    private boolean paid;

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }

    public int getItems() { return items; }
    public void setItems(int items) { this.items = items; }

    public String getOrderDate() { return orderDate; }
    public void setOrderDate(String orderDate) { this.orderDate = orderDate; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getShipping() { return shipping; }
    public void setShipping(String shipping) { this.shipping = shipping; }

    public int getDiscount() { return discount; }
    public void setDiscount(int discount) { this.discount = discount; }

    public boolean getPaid() { return paid; }
    public void setPaid(boolean paid) { this.paid = paid; }

    public boolean isPriority() { return "PRIORITY".equals(status); }
}