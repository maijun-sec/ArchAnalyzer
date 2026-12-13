package com.example.data;

/** A data class: mostly getters and setters, little behaviour. */
public class Customer {

    private String name;
    private String email;
    private String phone;
    private String tier;
    private int balance;
    private int points;
    private int age;
    private String address;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getTier() { return tier; }
    public void setTier(String tier) { this.tier = tier; }

    public int getBalance() { return balance; }
    public void setBalance(int balance) { this.balance = balance; }

    public int getPoints() { return points; }
    public void setPoints(int points) { this.points = points; }

    public int getAge() { return age; }
    public void setAge(int age) { this.age = age; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public boolean isVip() { return "VIP".equals(tier); }

    public void addPoints(int amount) { this.points += amount; }
}