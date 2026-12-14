package com.irctc.divi;

import com.irctc.jyot.Route;
import com.irctc.jyot.Train;
import java.util.HashMap;
import java.util.List;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import com.irctc.aditya.DatabaseConnection;
import com.irctc.aditya.InputValidator;

public class TrainStatusService {
    private final HashMap<String, TrainStatus> statuses = new HashMap<>();

    public TrainStatusService() {
        String today = LocalDate.now().toString();
        statuses.put("12011:" + today, new TrainStatus("12011", today, "Chandigarh", 0, "On Time"));
        statuses.put("12012:" + today, new TrainStatus("12012", today, "Mumbai", 0, "On Time"));
        statuses.put("12013:" + today, new TrainStatus("12013", today, "New Delhi", 0, "On Time"));
        statuses.put("12014:" + today, new TrainStatus("12014", today, "New Delhi", 0, "On Time"));
        statuses.put("12015:" + today, new TrainStatus("12015", today, "Kolkata", 0, "On Time"));
        statuses.put("12016:" + today, new TrainStatus("12016", today, "Bengaluru", 0, "On Time"));
    }

    public void update(Train train, String city, int delay) {
        update(train, LocalDate.now().toString(), city, delay);
    }

    public void update(Train train, String travelDate, String city, int delay) {
        if (train == null || train.getRoute() == null || delay < 0) {
            throw new IllegalArgumentException("Invalid train, route or delay.");
        }
        if (travelDate == null || travelDate.trim().isEmpty()) {
            throw new IllegalArgumentException("Journey date is required.");
        }
        try {
            InputValidator.validateTravelDate(travelDate);
        } catch (InputValidator.ValidationException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
        String cleanDate = travelDate.trim();
        int idx = train.getRoute().getStopIndex(city);
        if (idx < 0) {
            throw new IllegalArgumentException("Station '" + city + "' is not on train " + train.getTrainNumber() + "'s route.");
        }
        String canonicalCity = train.getRoute().getCities().get(idx);
        String runningStatus = delay == 0 ? "On Time" : "Delayed";
        if (DatabaseConnection.enabled()) {
            String sql = "INSERT INTO train_status(train_number,travel_date,city,delay_minutes,running_status) VALUES(?,?,?,?,?) "
                    + "ON DUPLICATE KEY UPDATE city=?,delay_minutes=?,running_status=?";
            try (Connection c = DatabaseConnection.connect(); PreparedStatement st = c.prepareStatement(sql)) {
                st.setString(1, train.getTrainNumber());
                st.setDate(2, java.sql.Date.valueOf(cleanDate));
                st.setString(3, canonicalCity);
                st.setInt(4, delay);
                st.setString(5, runningStatus);
                st.setString(6, canonicalCity);
                st.setInt(7, delay);
                st.setString(8, runningStatus);
                st.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalArgumentException("Database error: " + e.getMessage());
            }
        } else {
            statuses.put(train.getTrainNumber() + ":" + cleanDate,
                    new TrainStatus(train.getTrainNumber(), cleanDate, canonicalCity, delay, runningStatus));
        }
    }

    public TrainStatus getStatus(Train train) {
        return getStatus(train, LocalDate.now().toString());
    }

    public TrainStatus getStatus(Train train, String travelDate) {
        if (train == null || travelDate == null || travelDate.trim().isEmpty()) {
            return null;
        }
        String cleanDate = travelDate.trim();
        if (DatabaseConnection.enabled()) {
            String sql = "SELECT city, delay_minutes, running_status FROM train_status WHERE train_number = ? AND travel_date = ?";
            try (Connection c = DatabaseConnection.connect(); PreparedStatement st = c.prepareStatement(sql)) {
                st.setString(1, train.getTrainNumber());
                st.setDate(2, java.sql.Date.valueOf(cleanDate));
                try (ResultSet rs = st.executeQuery()) {
                    if (rs.next()) {
                        return new TrainStatus(train.getTrainNumber(), cleanDate,
                                rs.getString("city"), rs.getInt("delay_minutes"), rs.getString("running_status"));
                    }
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
                return null;
            }
            return null;
        }
        return statuses.get(train.getTrainNumber() + ":" + cleanDate);
    }

    public void show(Train train) {
        show(train, LocalDate.now().toString(), false);
    }

    public void show(Train train, boolean isCancelled) {
        show(train, LocalDate.now().toString(), isCancelled);
    }

    public void show(Train train, String travelDate, boolean isCancelled) {
        if (train == null) {
            System.out.println("Train not found.");
            return;
        }
        TrainStatus status = getStatus(train, travelDate);
        System.out.println("\n--- Train Running Status (Simulation) ---");
        System.out.println("Train Number           : " + train.getTrainNumber());
        System.out.println("Train Name             : " + train.getTrainName());
        System.out.println("Journey Date           : " + travelDate);

        if (isCancelled) {
            System.out.println("Running Status         : Cancelled");
            if (status != null) {
                System.out.println("Last Reported Station  : " + status.city);
            }
            return;
        }
        if (status == null) {
            System.out.println("Running Status         : Status Not Updated");
            System.out.println("Details                : No simulated status update available for this train yet.");
            return;
        }

        Route route = train.getRoute();
        int idx = route != null ? route.getStopIndex(status.city) : -1;
        String nextStation = "N/A";
        String schedArr = "N/A";
        String schedDep = "N/A";
        String expectedArr = "N/A";

        if (route != null && idx >= 0) {
            List<String> cities = route.getCities();
            List<String> arrs = route.getArrivalTimes();
            List<String> deps = route.getDepartureTimes();
            nextStation = (idx + 1 < cities.size()) ? cities.get(idx + 1) : "Destination Reached (Final Stop)";
            schedArr = arrs.get(idx);
            schedDep = deps.get(idx);
            expectedArr = calculateExpectedTime(schedArr, status.delay);
        }

        System.out.println("Current/Last Station   : " + status.city);
        System.out.println("Next Station           : " + nextStation);
        System.out.println("Scheduled Arrival      : " + schedArr);
        System.out.println("Scheduled Departure    : " + schedDep);
        System.out.println("Delay (minutes)        : " + status.delay + " min");
        System.out.println("Expected Arrival Time  : " + expectedArr);
        System.out.println("Running Status         : " + status.getRunningStatus(false));
    }

    private String calculateExpectedTime(String scheduled, int delayMinutes) {
        if (scheduled == null || "START".equalsIgnoreCase(scheduled) || "END".equalsIgnoreCase(scheduled)) {
            return "N/A";
        }
        try {
            LocalTime time = LocalTime.parse(scheduled.trim());
            return time.plusMinutes(delayMinutes).toString();
        } catch (DateTimeParseException e) {
            return "N/A";
        }
    }
}
