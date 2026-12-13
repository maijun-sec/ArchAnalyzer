package com.example.data;

/** A data class holding product state. */
public class Product {

    private String name;
    private int price;
    private int stock;
    private String category;
    private String supplier;
    private int rating;
    private int weight;
    private boolean active;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }

    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getSupplier() { return supplier; }
    public void setSupplier(String supplier) { this.supplier = supplier; }

    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = rating; }

    public int getWeight() { return weight; }
    public void setWeight(int weight) { this.weight = weight; }

    public boolean getActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isAvailable() { return active && stock > 0; }
}