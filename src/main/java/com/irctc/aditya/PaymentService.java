package com.irctc.aditya;

import com.irctc.aditya.Refund;
import com.irctc.aditya.PaymentMethod;
import com.irctc.aditya.RefundThread;
import com.irctc.aditya.Payment;
import com.irctc.aditya.SimulatedPayment;
import com.irctc.aditya.DatabaseConnection;
import java.util.HashMap;

public class PaymentService {
    private final HashMap<String,Payment> payments=new HashMap<>();
    private final HashMap<String,Refund> refunds=new HashMap<>();
    public PaymentService() {
        if (DatabaseConnection.enabled()) {
            try (java.sql.Connection c = DatabaseConnection.connect();
                 java.sql.Statement st = c.createStatement();
                 java.sql.ResultSet r = st.executeQuery("SELECT * FROM payment_record")) {
                while (r.next()) {
                    String reference = r.getString("reference_id");
                    payments.put(reference, new Payment(reference, r.getString("method"), r.getDouble("amount")));
                    double refunded = r.getDouble("refunded_amount");
                    if (refunded > 0) refunds.put(reference, new Refund(reference, refunded));
                }
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Cannot load payments: " + e.getMessage(), e);
            }
        }
    }

    public synchronized void pay(String pnr, String method, double amount) {
        pay(null, pnr, method, amount);
    }

    public synchronized void pay(java.sql.Connection conn, String pnr, String method, double amount) {
        PaymentMethod payment = new SimulatedPayment(method);
        if (!payment.accepts(amount)) throw new IllegalArgumentException("Invalid payment method or amount");
        if (!payments.containsKey(pnr)) {
            savePayment(conn, pnr, payment.name(), amount, 0);
            payments.put(pnr, new Payment(pnr, payment.name(), amount));
        }
    }

    public synchronized void recordTransferredPayment(java.sql.Connection conn, String pnr, String method, double amount) {
        if (amount <= 0) return;
        String base = (method != null && method.trim().equalsIgnoreCase("CARD")) ? "CARD" : "UPI";
        String tag = "TRANSFERRED-" + base;
        if (!payments.containsKey(pnr)) {
            savePayment(conn, pnr, tag, amount, 0);
            payments.put(pnr, new Payment(pnr, tag, amount));
        }
    }

    public synchronized void refund(String pnr) {
        Payment p=payments.get(pnr);
        if(p!=null && !refunds.containsKey(pnr)) {
            savePayment(null, pnr, p.method, p.amount, p.amount);
            refunds.put(pnr, new Refund(pnr, p.amount));
            System.out.println("Refund processed: Rs. "+p.amount);
        }
    }

    public synchronized void refundAmount(String pnr, double amount) {
        refundAmount(null, pnr, amount);
    }

    public synchronized void refundAmount(java.sql.Connection conn, String pnr, double amount) {
        if (amount <= 0) {
            return;
        }
        Payment p = payments.get(pnr);
        if (p != null && !refunds.containsKey(pnr)) {
            double finalRefund = Math.min(amount, p.amount);
            savePayment(conn, pnr, p.method, p.amount, finalRefund);
            refunds.put(pnr, new Refund(pnr, finalRefund));
            System.out.println("Refund processed: Rs. " + finalRefund);
        }
    }

    public synchronized Payment getPayment(String reference) {
        return payments.get(reference);
    }

    public synchronized Refund getRefund(String reference) {
        return refunds.get(reference);
    }

    public synchronized boolean isRefunded(String reference) {
        return refunds.containsKey(reference);
    }

    public synchronized void rollbackInMemoryPayment(String reference) {
        payments.remove(reference);
    }

    public synchronized void rollbackInMemoryRefund(String reference) {
        refunds.remove(reference);
    }

    public synchronized double getNetRevenue() {
        double total = 0;
        for (Payment p : payments.values()) {
            if (!p.method.startsWith("TRANSFERRED-")) total += p.amount;
        }
        for (Refund r : refunds.values()) total -= r.amount;
        return total;
    }

    public synchronized void report() {
        double total = getNetRevenue();
        System.out.println("Payments: "+payments.size()+" Refunds: "+refunds.size()+" Net revenue: "+total);
    }

    public synchronized void history(String pnr) {
        Payment payment=payments.get(pnr);
        if (payment==null) {
            System.out.println("No payment found.");
            return;
        }
        System.out.println(payment.method+" | Paid Rs. "+payment.amount);
        if (refunds.containsKey(pnr)) System.out.println("Refunded Rs. "+refunds.get(pnr).amount);
    }

    public synchronized int refundCount() {
        return refunds.size();
    }

    public synchronized void export() throws java.io.IOException {
        try (java.io.FileWriter file = new java.io.FileWriter("revenue.csv")) {
            file.write("reference,method,paid,refunded\n");
            java.util.Iterator<Payment> sorted=payments.values().stream().sorted((a,b) -> a.pnr.compareTo(b.pnr)).iterator();
            while(sorted.hasNext()) {
                Payment p=sorted.next();
                double refunded=0;
                if (refunds.containsKey(p.pnr)) refunded=refunds.get(p.pnr).amount;
                file.write(p.pnr+","+p.method+","+p.amount+","+refunded+"\n");
            }
        }
    }

    public void refundAll(java.util.List<String> references) {
        java.util.ArrayList<RefundThread> threads=new java.util.ArrayList<>();
        for(String reference:references) {
            RefundThread worker=new RefundThread(this,reference);
            threads.add(worker);
            worker.start();
        }
        for(RefundThread worker:threads) {
            try {
                worker.join();
            }
            catch(InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public synchronized void archive() throws java.sql.SQLException {
        if(!com.irctc.aditya.DatabaseConnection.enabled()) {
            System.out.println("MySQL archive disabled.");
            return;
        }
        double paid=0, refunded=0;
        for(Payment p:payments.values()) {
            if (!p.method.startsWith("TRANSFERRED-")) paid+=p.amount;
        }
        for(Refund r:refunds.values()) refunded+=r.amount;
        try(java.sql.Connection c=com.irctc.aditya.DatabaseConnection.connect();
        java.sql.PreparedStatement st=c.prepareStatement("INSERT INTO revenue_archive(paid,refunded,payment_count,refund_count) VALUES(?,?,?,?)")) {
            st.setDouble(1,paid);
            st.setDouble(2,refunded);
            st.setInt(3,payments.size());
            st.setInt(4,refunds.size());
            st.executeUpdate();
        }
        System.out.println("Revenue snapshot saved in MySQL.");
    }
    private void savePayment(java.sql.Connection externalConn, String reference, String method, double amount, double refunded) {
        if (!DatabaseConnection.enabled()) return;
        String sql = "INSERT INTO payment_record VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE refunded_amount = ?";
        try {
            if (externalConn != null) {
                try (java.sql.PreparedStatement st = externalConn.prepareStatement(sql)) {
                    st.setString(1, reference);
                    st.setString(2, method);
                    st.setDouble(3, amount);
                    st.setDouble(4, refunded);
                    st.setDouble(5, refunded);
                    st.executeUpdate();
                }
            } else {
                try (java.sql.Connection c = DatabaseConnection.connect();
                     java.sql.PreparedStatement st = c.prepareStatement(sql)) {
                    st.setString(1, reference);
                    st.setString(2, method);
                    st.setDouble(3, amount);
                    st.setDouble(4, refunded);
                    st.setDouble(5, refunded);
                    st.executeUpdate();
                }
            }
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Payment persistence failed: " + e.getMessage(), e);
        }
    }
}
