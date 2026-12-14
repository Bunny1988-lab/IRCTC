package com.irctc.divi;

import java.time.LocalDate;

public class TrainStatus {
    public final String trainNumber, travelDate, city, runningStatus;
    public final int delay;

    public TrainStatus(String trainNumber, String city, int delay) {
        this(trainNumber, LocalDate.now().toString(), city, delay, delay == 0 ? "On Time" : "Delayed");
    }

    public TrainStatus(String trainNumber, String travelDate, String city, int delay, String runningStatus) {
        this.trainNumber = trainNumber;
        this.travelDate = travelDate;
        this.city = city;
        this.delay = delay;
        this.runningStatus = runningStatus;
    }

    public String getRunningStatus(boolean cancelled) {
        if (cancelled || "Cancelled".equalsIgnoreCase(runningStatus)) {
            return "Cancelled";
        }
        return delay == 0 ? "On Time" : "Delayed";
    }

    public String toString() {
        return trainNumber + " (" + travelDate + ") at " + city + " | Delay: " + delay + " min | Status: " + getRunningStatus(false) + " (simulation)";
    }
}
