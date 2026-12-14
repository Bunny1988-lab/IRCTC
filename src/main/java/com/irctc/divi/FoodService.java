package com.irctc.divi;

import com.irctc.aditya.PaymentService;
import java.util.LinkedList;
import java.util.ArrayList;

public class FoodService {
    private final LinkedList<FoodOrder> queue=new LinkedList<>();
    private final ArrayList<FoodOrder> orders=new ArrayList<>();
    public final FoodMenu menu=new FoodMenu();
    private com.irctc.aditya.PaymentService payments;
    public synchronized void setPayments(com.irctc.aditya.PaymentService payments) {
        this.payments = payments;
        if (com.irctc.aditya.DatabaseConnection.enabled()) {
            try (java.sql.Connection c = com.irctc.aditya.DatabaseConnection.connect();
                 java.sql.Statement st = c.createStatement();
                 java.sql.ResultSet r = st.executeQuery("SELECT * FROM food_order")) {
                while (r.next()) {
                    FoodOrder order = new FoodOrder(r.getString("pnr"), r.getString("item"));
                    order.reference = r.getString("reference_id");
                    order.price = r.getInt("price");
                    order.status = r.getString("status");
                    orders.add(order);
                    if ("QUEUED".equals(order.status) || "PREPARING".equals(order.status)) queue.add(order);
                }
                notifyAll();
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Cannot load food orders: " + e.getMessage(), e);
            }
        }
    }

    public FoodService() {
        Thread worker=new Thread(() -> process());
        worker.setDaemon(true);
        worker.start();
    }

    public synchronized void order(String pnr,FoodItem item,String method) {
        FoodOrder order=new FoodOrder(pnr,item.name);
        order.reference="FOOD-"+pnr+"-"+(orders.size()+1);
        order.price=item.price;
        payments.pay(order.reference,method,item.price);
        saveOrder(order);
        orders.add(order);
        queue.add(order);
        notifyAll();
        System.out.println("Order placed: "+order.reference);
    }

    private void process() {
        while(true) {
            FoodOrder order;
            synchronized(this) {
                while(queue.isEmpty()) {
                    try {
                        wait();
                    } catch(InterruptedException e) {
                        return;
                    }
                }
                order=queue.remove();
                order.status="PREPARING";
                saveOrder(order);
            }
            try {
                Thread.sleep(1000);
            } catch(InterruptedException e) {
                return;
            }
            synchronized(this) {
                if (!order.status.equals("CANCELLED")) {
                    order.status = "DELIVERED";
                    saveOrder(order);
                }
            }
        }
    }

    // System-level cancellation used only when a train is cancelled by the railway.
    public synchronized void cancelForTrainCancellation(String pnr) {
        for(FoodOrder o:orders) if(o.pnr.equals(pnr)&&!o.status.equals("DELIVERED")&&!o.status.equals("CANCELLED")) {
            o.status="CANCELLED";
            saveOrder(o);
            if(payments!=null && !o.reference.isEmpty()) payments.refund(o.reference);
        }
        java.util.Iterator<FoodOrder> it = queue.iterator();
        while (it.hasNext()) {
            if (it.next().pnr.equals(pnr)) {
                it.remove();
            }
        }
    }

    public synchronized void history(String pnr) {
        java.util.Iterator<FoodOrder> matching=orders.stream().filter(o -> o.pnr.equals(pnr)).iterator();
        while(matching.hasNext()) {
            FoodOrder o=matching.next();
            System.out.println(o.reference+" | "+o.item+" | Rs. "+o.price+" | "+o.status);
        }
    }

    public synchronized String status(String reference) {
        for(FoodOrder o:orders) if(o.reference.equals(reference)) return o.status;
        return "NOT FOUND";
    }

    public synchronized ArrayList<FoodOrder> getOrdersForPnr(String pnr) {
        ArrayList<FoodOrder> list = new ArrayList<>();
        for (FoodOrder o : orders) {
            if (o.pnr.equals(pnr)) {
                list.add(o);
            }
        }
        return list;
    }

    public synchronized void transferOrderPnr(FoodOrder order, String newPnr) {
        transferOrderPnr(null, order, newPnr);
    }

    public synchronized void transferOrderPnr(java.sql.Connection externalConn, FoodOrder order, String newPnr) {
        if (order == null || newPnr == null || newPnr.trim().isEmpty()) {
            return;
        }
        order.pnr = newPnr.trim();
        if (com.irctc.aditya.DatabaseConnection.enabled()) {
            String sql = "UPDATE food_order SET pnr = ? WHERE reference_id = ?";
            try {
                if (externalConn != null) {
                    try (java.sql.PreparedStatement st = externalConn.prepareStatement(sql)) {
                        st.setString(1, order.pnr);
                        st.setString(2, order.reference);
                        st.executeUpdate();
                    }
                } else {
                    try (java.sql.Connection c = com.irctc.aditya.DatabaseConnection.connect();
                         java.sql.PreparedStatement st = c.prepareStatement(sql)) {
                        st.setString(1, order.pnr);
                        st.setString(2, order.reference);
                        st.executeUpdate();
                    }
                }
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Food order transfer failed: " + e.getMessage(), e);
            }
        }
    }
    private void saveOrder(FoodOrder order) {
        if (!com.irctc.aditya.DatabaseConnection.enabled()) return;
        String sql = "INSERT INTO food_order VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE status = ?";
        try (java.sql.Connection c = com.irctc.aditya.DatabaseConnection.connect();
             java.sql.PreparedStatement st = c.prepareStatement(sql)) {
            st.setString(1, order.reference);
            st.setString(2, order.pnr);
            st.setString(3, order.item);
            st.setInt(4, order.price);
            st.setString(5, order.status);
            st.setString(6, order.status);
            st.executeUpdate();
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Food order persistence failed: " + e.getMessage(), e);
        }
    }
}
