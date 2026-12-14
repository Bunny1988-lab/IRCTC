package com.irctc.aditya;

import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService;
import com.irctc.jyot.Route;
import com.irctc.jyot.Train;
import java.util.List;

public class RecoveryFareCalculator {

    public static class FareBreakdown {
        public final double originalFare;
        public final double eligibleRefund;
        public final double replacementFare;
        public final double additionalPayment;
        public final double excessRefund;

        public FareBreakdown(double originalFare, double eligibleRefund, double replacementFare) {
            this.originalFare = originalFare;
            this.eligibleRefund = eligibleRefund;
            this.replacementFare = replacementFare;
            if (replacementFare > eligibleRefund) {
                this.additionalPayment = replacementFare - eligibleRefund;
                this.excessRefund = 0.0;
            } else {
                this.additionalPayment = 0.0;
                this.excessRefund = eligibleRefund - replacementFare;
            }
        }
    }

    public static double calculateLegFare(Train train, String fromCity, String toCity,
                                          String travelClass, List<BookingService.PassengerInput> passengers) {
        if (train == null || train.getRoute() == null || passengers == null || passengers.isEmpty()) {
            return 0.0;
        }
        Route route = train.getRoute();
        double distanceKm = route.getDistanceBetween(fromCity, toCity);
        double total = 0.0;
        for (BookingService.PassengerInput p : passengers) {
            total += FareCalculator.calculateFare(travelClass, distanceKm, p.getAge());
        }
        return total;
    }

    // Project rule: disrupted affected leg qualifies for 100% simulated refund of that leg's fare.
    public static double calculateEligibleRefund(Booking affectedBooking) {
        if (affectedBooking == null || "REPLACED".equalsIgnoreCase(affectedBooking.getStatus())
                || "CANCELLED".equalsIgnoreCase(affectedBooking.getStatus())) {
            return 0.0;
        }
        return affectedBooking.getTotalFare();
    }

    public static FareBreakdown calculateRecoveryBreakdown(Booking affectedBooking, double replacementFare) {
        double originalFare = affectedBooking != null ? affectedBooking.getTotalFare() : 0.0;
        double eligibleRefund = calculateEligibleRefund(affectedBooking);
        return new FareBreakdown(originalFare, eligibleRefund, replacementFare);
    }

    public static void printSummary(FareBreakdown b) {
        System.out.println("\n--- RailRescue Financial Summary ---");
        System.out.printf("Original Affected Ticket : Rs. %.2f%n", b.originalFare);
        System.out.printf("Eligible Refund          : Rs. %.2f%n", b.eligibleRefund);
        System.out.printf("Replacement Ticket Fare  : Rs. %.2f%n", b.replacementFare);
        System.out.printf("Additional Payment       : Rs. %.2f%n", b.additionalPayment);
        System.out.printf("Excess Refund Returned   : Rs. %.2f%n", b.excessRefund);
    }
}
