package com.irctc.aditya;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class RecoveryPaymentService {

    public static class RecoveryRecord {
        public int recoveryId;
        public final int journeyId;
        public final String affectedPnr;
        public final String disruptionReason;
        public final double originalFare;
        public final double refundAmount;
        public final double additionalPayment;
        public final String recoveryStatus;
        public final String recoveredAt;
        public final List<String> replacementPnrs = new ArrayList<>();

        public RecoveryRecord(int recoveryId, int journeyId, String affectedPnr, String disruptionReason,
                              double originalFare, double refundAmount, double additionalPayment,
                              String recoveryStatus, String recoveredAt) {
            this.recoveryId = recoveryId;
            this.journeyId = journeyId;
            this.affectedPnr = affectedPnr;
            this.disruptionReason = disruptionReason;
            this.originalFare = originalFare;
            this.refundAmount = refundAmount;
            this.additionalPayment = additionalPayment;
            this.recoveryStatus = recoveryStatus;
            this.recoveredAt = recoveredAt;
        }
    }

    private final PaymentService paymentService;
    private final ArrayList<RecoveryRecord> records = new ArrayList<>();
    private final HashSet<String> settledPnrs = new HashSet<>();
    private int nextDemoId = 1;

    public RecoveryPaymentService(PaymentService paymentService) {
        this.paymentService = paymentService;
        if (DatabaseConnection.enabled()) {
            loadRecords();
        }
    }

    private void loadRecords() {
        String sql = "SELECT * FROM recovery_record ORDER BY recovery_id";
        try (Connection c = DatabaseConnection.connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                RecoveryRecord rec = new RecoveryRecord(
                        rs.getInt("recovery_id"),
                        rs.getInt("journey_id"),
                        rs.getString("affected_pnr"),
                        rs.getString("disruption_reason"),
                        rs.getDouble("original_fare"),
                        rs.getDouble("refund_amount"),
                        rs.getDouble("additional_payment"),
                        rs.getString("recovery_status"),
                        rs.getTimestamp("recovered_at").toString()
                );
                records.add(rec);
                settledPnrs.add(rec.affectedPnr);
            }
            for (RecoveryRecord rec : records) {
                try (PreparedStatement pst = c.prepareStatement(
                        "SELECT replacement_pnr FROM recovery_booking WHERE recovery_id = ? ORDER BY leg_number")) {
                    pst.setInt(1, rec.recoveryId);
                    try (ResultSet prs = pst.executeQuery()) {
                        while (prs.next()) {
                            rec.replacementPnrs.add(prs.getString("replacement_pnr"));
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot load recovery records: " + e.getMessage(), e);
        }
    }

    public synchronized boolean isAlreadySettled(String affectedPnr) {
        return affectedPnr != null && settledPnrs.contains(affectedPnr.trim());
    }

    public synchronized void settle(Connection conn, String affectedPnr,
                                    RecoveryFareCalculator.FareBreakdown breakdown, String method) {
        if (affectedPnr == null || settledPnrs.contains(affectedPnr)) {
            throw new IllegalStateException("Duplicate financial settlement blocked for PNR " + affectedPnr);
        }
        if (breakdown.additionalPayment < 0 || breakdown.excessRefund < 0) {
            throw new IllegalArgumentException("Negative recovery amount is not allowed.");
        }
        if (breakdown.additionalPayment > 0) {
            if (method == null || !(method.trim().equalsIgnoreCase("UPI") || method.trim().equalsIgnoreCase("CARD"))) {
                throw new IllegalArgumentException("Invalid payment method. Only UPI and CARD are accepted.");
            }
            String ref = "REC-" + affectedPnr;
            paymentService.pay(conn, ref, method.trim().toUpperCase(), breakdown.additionalPayment);
        } else if (breakdown.excessRefund > 0) {
            paymentService.refundAmount(conn, affectedPnr, breakdown.excessRefund);
        }
        settledPnrs.add(affectedPnr);
    }

    public synchronized void rollbackSettlement(String affectedPnr, boolean hadExistingRefund) {
        if (affectedPnr != null) {
            settledPnrs.remove(affectedPnr);
            paymentService.rollbackInMemoryPayment("REC-" + affectedPnr);
            if (!hadExistingRefund) {
                paymentService.rollbackInMemoryRefund(affectedPnr);
            }
        }
    }

    public synchronized RecoveryRecord saveRecoveryRecord(Connection conn, int journeyId, String affectedPnr,
                                                          String reason, RecoveryFareCalculator.FareBreakdown breakdown,
                                                          List<String> replacementPnrs) throws SQLException {
        RecoveryRecord rec = new RecoveryRecord(
                0, journeyId, affectedPnr, reason,
                breakdown.originalFare, breakdown.excessRefund, breakdown.additionalPayment,
                "RECOVERED", java.time.LocalDateTime.now().toString()
        );
        rec.replacementPnrs.addAll(replacementPnrs);

        if (DatabaseConnection.enabled()) {
            String sql = "INSERT INTO recovery_record(journey_id, affected_pnr, disruption_reason, original_fare, refund_amount, additional_payment, recovery_status) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement st = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                st.setInt(1, journeyId);
                st.setString(2, affectedPnr);
                st.setString(3, reason);
                st.setDouble(4, breakdown.originalFare);
                st.setDouble(5, breakdown.excessRefund);
                st.setDouble(6, breakdown.additionalPayment);
                st.setString(7, "RECOVERED");
                st.executeUpdate();
                try (ResultSet keys = st.getGeneratedKeys()) {
                    if (keys.next()) {
                        rec.recoveryId = keys.getInt(1);
                    }
                }
            }
            String legSql = "INSERT INTO recovery_booking(recovery_id, replacement_pnr, leg_number) VALUES (?, ?, ?)";
            try (PreparedStatement lst = conn.prepareStatement(legSql)) {
                for (int i = 0; i < replacementPnrs.size(); i++) {
                    lst.setInt(1, rec.recoveryId);
                    lst.setString(2, replacementPnrs.get(i));
                    lst.setInt(3, i + 1);
                    lst.executeUpdate();
                }
            }
        } else {
            rec.recoveryId = nextDemoId++;
        }
        return rec;
    }

    public synchronized void commitRecoveryRecord(RecoveryRecord rec, String affectedPnr) {
        if (rec != null) {
            records.add(rec);
        }
        if (affectedPnr != null) {
            settledPnrs.add(affectedPnr);
        }
    }

    public synchronized List<RecoveryRecord> getAllRecords() {
        return new ArrayList<>(records);
    }

    public synchronized void printAdminSummary() {
        double totalRefunds = 0.0;
        double totalAdditional = 0.0;
        for (RecoveryRecord rec : records) {
            totalRefunds += rec.refundAmount;
            totalAdditional += rec.additionalPayment;
        }
        System.out.println("\n--- RailRescue Recovery Summary ---");
        System.out.println("Total Successful Recoveries : " + records.size());
        System.out.printf("Total Excess Refunds Issued : Rs. %.2f%n", totalRefunds);
        System.out.printf("Total Additional Revenue    : Rs. %.2f%n", totalAdditional);
    }
}
