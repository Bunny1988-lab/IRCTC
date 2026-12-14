package com.irctc.harbin;

import com.irctc.divi.JourneyMonitor;
import com.irctc.divi.TrainStatusService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ConnectingJourney {
    private int journeyId;
    private final String username;
    private String firstPnr;
    private String secondPnr;
    private final List<String> activePnrs = new ArrayList<>();
    private String journeyStatus;
    private final String createdAt;

    public ConnectingJourney(int journeyId, String username, String firstPnr, String secondPnr,
                             String journeyStatus, String createdAt) {
        this.journeyId = journeyId;
        this.username = username;
        this.firstPnr = firstPnr;
        this.secondPnr = secondPnr;
        this.journeyStatus = journeyStatus;
        this.createdAt = createdAt;
        this.activePnrs.add(firstPnr);
        if (secondPnr != null && !secondPnr.equals(firstPnr)) {
            this.activePnrs.add(secondPnr);
        }
    }

    public int getJourneyId() {
        return journeyId;
    }

    public void setJourneyId(int journeyId) {
        this.journeyId = journeyId;
    }

    public String getUsername() {
        return username;
    }

    public String getFirstPnr() {
        return firstPnr;
    }

    public void setFirstPnr(String firstPnr) {
        this.firstPnr = firstPnr;
    }

    public String getSecondPnr() {
        return secondPnr;
    }

    public void setSecondPnr(String secondPnr) {
        this.secondPnr = secondPnr;
    }

    public List<String> getActivePnrs() {
        return new ArrayList<>(activePnrs);
    }

    public void setActivePnrs(List<String> pnrs) {
        activePnrs.clear();
        if (pnrs != null) {
            for (String p : pnrs) {
                if (p != null && !activePnrs.contains(p)) {
                    activePnrs.add(p);
                }
            }
        }
    }

    public String getJourneyStatus() {
        return journeyStatus;
    }

    public void setJourneyStatus(String journeyStatus) {
        this.journeyStatus = journeyStatus;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public static void validateLink(String username, Booking first, Booking second,
                                    BookingService bookingService, TrainStatusService statusService)
            throws BookingService.BookingException {
        if (first == null || second == null) {
            throw new BookingService.BookingException("Both PNRs must exist.");
        }
        if (first.getPnr().equals(second.getPnr())) {
            throw new BookingService.BookingException("Cannot link the same PNR to itself.");
        }
        if (!first.getBookedByUsername().equalsIgnoreCase(username)
                || !second.getBookedByUsername().equalsIgnoreCase(username)) {
            throw new BookingService.BookingException("Both PNRs must belong to your account.");
        }
        if (!"CONFIRMED".equalsIgnoreCase(first.getStatus())
                || !"CONFIRMED".equalsIgnoreCase(second.getStatus())) {
            throw new BookingService.BookingException("Both tickets must be CONFIRMED and active.");
        }
        if (!first.getDestinationCity().equalsIgnoreCase(second.getSourceCity())) {
            throw new BookingService.BookingException("First train destination (" + first.getDestinationCity()
                    + ") must match second train boarding station (" + second.getSourceCity() + ").");
        }
        if (first.getPassengers().size() != second.getPassengers().size()) {
            throw new BookingService.BookingException("Passenger counts on both PNRs do not match.");
        }
        for (int i = 0; i < first.getPassengers().size(); i++) {
            String n1 = first.getPassengers().get(i).getName().trim();
            String n2 = second.getPassengers().get(i).getName().trim();
            if (!n1.equalsIgnoreCase(n2)) {
                throw new BookingService.BookingException("Passenger group details do not match between PNRs.");
            }
        }
        LocalDateTime arr1 = JourneyMonitor.getScheduledStopTime(first.getTrain(), first.getTravelDate(),
                first.getDestinationCity(), true);
        LocalDateTime dep2 = JourneyMonitor.getScheduledStopTime(second.getTrain(), second.getTravelDate(),
                second.getSourceCity(), false);
        if (arr1 == null || dep2 == null || arr1.plusMinutes(JourneyMonitor.MIN_TRANSFER_MINUTES).isAfter(dep2)) {
            throw new BookingService.BookingException("Scheduled connection is not feasible (minimum 30 minutes transfer required).");
        }
    }
}
