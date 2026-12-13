package com.irctc.jyot;

import java.time.LocalDateTime;

public class RecoveryPlan {

    public final Train firstTrain;
    public final Train secondTrain;
    public final String firstTravelDate;
    public final String secondTravelDate;
    public final String fromCity;
    public final String viaCity;
    public final String toCity;
    public final String travelClass;
    public final LocalDateTime departureTime;
    public final LocalDateTime arrivalTime;
    public final long totalDurationMinutes;
    public final int confirmedSeatsAvailable;
    public final double totalFare;
    public String category;

    public RecoveryPlan(Train firstTrain, Train secondTrain, String firstTravelDate, String secondTravelDate,
                        String fromCity, String viaCity, String toCity, String travelClass,
                        LocalDateTime departureTime, LocalDateTime arrivalTime, long totalDurationMinutes,
                        int confirmedSeatsAvailable, double totalFare) {
        this.firstTrain = firstTrain;
        this.secondTrain = secondTrain;
        this.firstTravelDate = firstTravelDate;
        this.secondTravelDate = secondTravelDate;
        this.fromCity = fromCity;
        this.viaCity = viaCity;
        this.toCity = toCity;
        this.travelClass = travelClass;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.totalDurationMinutes = totalDurationMinutes;
        this.confirmedSeatsAvailable = confirmedSeatsAvailable;
        this.totalFare = totalFare;
    }

    public boolean isDirect() {
        return secondTrain == null;
    }

    public String getTrainSummary() {
        if (isDirect()) {
            return firstTrain.getTrainNumber() + " (" + firstTrain.getTrainName() + ")";
        }
        return firstTrain.getTrainNumber() + " + " + secondTrain.getTrainNumber()
                + " (" + fromCity + " -> " + viaCity + " -> " + toCity + ")";
    }

    public String getUniqueKey() {
        if (isDirect()) {
            return firstTrain.getTrainNumber() + "@" + firstTravelDate;
        }
        return firstTrain.getTrainNumber() + "@" + firstTravelDate + "+"
                + secondTrain.getTrainNumber() + "@" + secondTravelDate;
    }

    public void display(int optionNumber) {
        System.out.println("\nOption " + optionNumber + " - " + category);
        if (isDirect()) {
            System.out.println("Train: " + firstTrain.getTrainNumber() + " (" + firstTrain.getTrainName() + ")");
        } else {
            System.out.println("Route: " + fromCity + " -> " + viaCity + " -> " + toCity
                    + " (Trains: " + firstTrain.getTrainNumber() + " + " + secondTrain.getTrainNumber() + ")");
        }
        System.out.println("Departure: " + departureTime.toLocalDate() + " " + departureTime.toLocalTime());
        System.out.println("Arrival: " + arrivalTime.toLocalDate() + " " + arrivalTime.toLocalTime() + " (" + totalDurationMinutes + " min)");
        System.out.println("Confirmed Seats Available: " + confirmedSeatsAvailable);
        System.out.printf("Total Fare: Rs. %.2f%n", totalFare);
    }
}
