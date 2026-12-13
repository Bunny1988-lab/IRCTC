package com.irctc.aditya;

public class SimulatedPayment implements PaymentMethod {
    private final String method;
    public SimulatedPayment(String method) {
        this.method = method.trim().toUpperCase();
    }

    public String name() {
        return method;
    }

    public boolean accepts(double amount) {
        return amount > 0 && (method.equals("UPI") || method.equals("CARD"));
    }
}
