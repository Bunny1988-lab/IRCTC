package com.irctc.aditya;

public interface PaymentMethod {
    String name();
    boolean accepts(double amount);
}
