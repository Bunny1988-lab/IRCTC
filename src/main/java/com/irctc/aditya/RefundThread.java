package com.irctc.aditya;

import com.irctc.aditya.PaymentService;

public class RefundThread extends Thread {
    private final PaymentService payments;
    private final String pnr;
    public RefundThread(PaymentService payments, String pnr) {
        this.payments=payments;
        this.pnr=pnr;
    }

    public void run() {
        payments.refund(pnr);
    }
}
