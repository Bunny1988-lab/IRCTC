package com.irctc.divi;

import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService;
import com.irctc.harbin.ConnectingJourney;
import com.irctc.jyot.Route;
import com.irctc.jyot.Train;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public class JourneyMonitor {

    public static final int MIN_TRANSFER_MINUTES = 30;

    public static LocalDateTime getScheduledStopTime(Train train, String travelDate, String city, boolean isArrival) {
        if (train == null || train.getRoute() == null || travelDate == null || city == null) {
            return null;
        }
        Route route = train.getRoute();
        int targetIdx = route.getStopIndex(city);
        if (targetIdx < 0) {
            return null;
        }
        List<String> arrs = route.getArrivalTimes();
        List<String> deps = route.getDepartureTimes();
        LocalDate currentDate = LocalDate.parse(travelDate.trim());
        LocalTime lastTime = LocalTime.parse(deps.get(0).trim());

        if (targetIdx == 0) {
            return LocalDateTime.of(currentDate, lastTime);
        }

        for (int i = 1; i < route.getCities().size(); i++) {
            LocalTime arrTime = LocalTime.parse(arrs.get(i).trim());
            if (arrTime.isBefore(lastTime)) {
                currentDate = currentDate.plusDays(1);
            }
            LocalDateTime arrDateTime = LocalDateTime.of(currentDate, arrTime);
            lastTime = arrTime;

            if (i == targetIdx && isArrival) {
                return arrDateTime;
            }
            if (i < route.getCities().size() - 1) {
                LocalTime depTime = LocalTime.parse(deps.get(i).trim());
                if (depTime.isBefore(lastTime)) {
                    currentDate = currentDate.plusDays(1);
                }
                LocalDateTime depDateTime = LocalDateTime.of(currentDate, depTime);
                lastTime = depTime;
                if (i == targetIdx && !isArrival) {
                    return depDateTime;
                }
            }
        }
        return null;
    }

    public static LocalDateTime getExpectedStopTime(Train train, String travelDate, String city,
                                                    boolean isArrival, TrainStatusService statusService) {
        LocalDateTime scheduled = getScheduledStopTime(train, travelDate, city, isArrival);
        if (scheduled == null || statusService == null) {
            return scheduled;
        }
        TrainStatus status = statusService.getStatus(train, travelDate);
        if (status != null && status.delay > 0) {
            return scheduled.plusMinutes(status.delay);
        }
        return scheduled;
    }

    public static String evaluateJourneyStatus(ConnectingJourney journey, BookingService bookingService,
                                               TrainStatusService statusService) {
        if (journey == null) {
            return "CANCELLED";
        }
        List<String> active = journey.getActivePnrs();
        if ("RECOVERED".equalsIgnoreCase(journey.getJourneyStatus())) {
            boolean allOk = !active.isEmpty();
            for (String pnr : active) {
                Booking b = bookingService.getPnrStatus(pnr);
                if (b == null || "CANCELLED".equalsIgnoreCase(b.getStatus())
                        || bookingService.isTrainCancelled(b.getTrain().getTrainNumber(), b.getTravelDate())) {
                    allOk = false;
                    break;
                }
            }
            if (allOk) {
                return "RECOVERED";
            }
            return "DISRUPTED";
        }
        Booking first = bookingService.getPnrStatus(journey.getFirstPnr());
        Booking second = bookingService.getPnrStatus(journey.getSecondPnr());
        return evaluatePairStatus(first, second, bookingService, statusService);
    }

    public static String evaluatePairStatus(Booking first, Booking second, BookingService bookingService,
                                            TrainStatusService statusService) {
        if (first == null || second == null) {
            return "CANCELLED";
        }
        boolean leg1Cancelled = bookingService.isTrainCancelled(first.getTrain().getTrainNumber(), first.getTravelDate())
                || "CANCELLED".equalsIgnoreCase(first.getStatus());
        if (first.getPnr().equals(second.getPnr())) {
            return leg1Cancelled ? "DISRUPTED" : "SAFE";
        }
        boolean leg2Cancelled = bookingService.isTrainCancelled(second.getTrain().getTrainNumber(), second.getTravelDate())
                || "CANCELLED".equalsIgnoreCase(second.getStatus());

        if (leg1Cancelled || leg2Cancelled) {
            return "DISRUPTED";
        }

        LocalDateTime expectedArr1 = getExpectedStopTime(first.getTrain(), first.getTravelDate(),
                first.getDestinationCity(), true, statusService);
        LocalDateTime expectedDep2 = getExpectedStopTime(second.getTrain(), second.getTravelDate(),
                second.getSourceCity(), false, statusService);
        if (expectedArr1 == null || expectedDep2 == null) {
            return "DISRUPTED";
        }

        if (expectedArr1.plusMinutes(MIN_TRANSFER_MINUTES).isAfter(expectedDep2)) {
            return "DISRUPTED";
        }
        TrainStatus s1 = statusService.getStatus(first.getTrain(), first.getTravelDate());
        if (s1 != null && s1.delay > 0 && expectedArr1.plusMinutes(45).isAfter(expectedDep2)) {
            return "AT RISK";
        }
        return "SAFE";
    }

    public static String buildDisruptionReason(Booking first, Booking second, BookingService bookingService,
                                               TrainStatusService statusService) {
        boolean leg1Cancelled = bookingService.isTrainCancelled(first.getTrain().getTrainNumber(), first.getTravelDate())
                || "CANCELLED".equalsIgnoreCase(first.getStatus());
        boolean leg2Cancelled = bookingService.isTrainCancelled(second.getTrain().getTrainNumber(), second.getTravelDate())
                || "CANCELLED".equalsIgnoreCase(second.getStatus());
        if (leg1Cancelled) {
            return "Train " + first.getTrain().getTrainNumber() + " cancelled on " + first.getTravelDate();
        }
        if (leg2Cancelled) {
            return "Train " + second.getTrain().getTrainNumber() + " cancelled on " + second.getTravelDate();
        }
        TrainStatus s1 = statusService.getStatus(first.getTrain(), first.getTravelDate());
        LocalDateTime arr1 = getExpectedStopTime(first.getTrain(), first.getTravelDate(),
                first.getDestinationCity(), true, statusService);
        LocalDateTime dep2 = getExpectedStopTime(second.getTrain(), second.getTravelDate(),
                second.getSourceCity(), false, statusService);
        int delay = s1 != null ? s1.delay : 0;
        return "Train " + first.getTrain().getTrainNumber() + " delayed by " + delay + " min; expected arrival "
                + (arr1 != null ? (arr1.toLocalDate() + " " + arr1.toLocalTime()) : "N/A")
                + " vs connecting departure " + (dep2 != null ? (dep2.toLocalDate() + " " + dep2.toLocalTime()) : "N/A");
    }

    public static void showLoginAlerts(String username, List<ConnectingJourney> journeys,
                                       BookingService bookingService, TrainStatusService statusService) {
        if (journeys == null || journeys.isEmpty()) {
            return;
        }
        for (ConnectingJourney j : journeys) {
            if (!j.getUsername().equalsIgnoreCase(username)) {
                continue;
            }
            String liveStatus = evaluateJourneyStatus(j, bookingService, statusService);
            if ("DISRUPTED".equals(liveStatus) || "AT RISK".equals(liveStatus)) {
                Booking first = bookingService.getPnrStatus(j.getFirstPnr());
                Booking second = bookingService.getPnrStatus(j.getSecondPnr());
                if (first == null || second == null) {
                    continue;
                }
                LocalDateTime arr1 = getExpectedStopTime(first.getTrain(), first.getTravelDate(),
                        first.getDestinationCity(), true, statusService);
                LocalDateTime dep2 = getExpectedStopTime(second.getTrain(), second.getTravelDate(),
                        second.getSourceCity(), false, statusService);
                TrainStatus s1 = statusService.getStatus(first.getTrain(), first.getTravelDate());
                int delay = s1 != null ? s1.delay : 0;

                System.out.println("\n======= RAILRESCUE ALERT =======");
                System.out.println("Journey ID: " + j.getJourneyId());
                System.out.println("Original Journey: " + first.getSourceCity() + " -> "
                        + first.getDestinationCity() + " -> " + second.getDestinationCity());
                if (delay > 0) {
                    System.out.println("Train " + first.getTrain().getTrainNumber() + " is delayed by " + delay + " minutes.");
                }
                if (arr1 != null) {
                    System.out.println("Your expected arrival at " + first.getDestinationCity() + " is " + arr1.toLocalDate() + " " + arr1.toLocalTime() + ".");
                }
                if (dep2 != null) {
                    System.out.println("Your connecting train departs at " + dep2.toLocalDate() + " " + dep2.toLocalTime() + ".");
                }
                System.out.println("Your connecting journey is " + liveStatus.toLowerCase() + ".");
                System.out.println("Open RailRescue to find alternative trains.");
                System.out.println("================================");
            }
        }
    }
}
