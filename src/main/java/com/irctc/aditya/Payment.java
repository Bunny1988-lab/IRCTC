package com.irctc.aditya;

public class Payment {
    public final String pnr, method;
    public final double amount;
    public Payment(String pnr,String method,double amount) {
        this.pnr=pnr;
        this.method=method;
        this.amount=amount;
    }
}
