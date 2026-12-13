package com.irctc.jyot;

import com.irctc.aditya.RecoveryFareCalculator;
import com.irctc.divi.JourneyMonitor;
import com.irctc.divi.TrainStatusService;
import com.irctc.harbin.BookingService;
import com.irctc.harbin.Coach;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

public class AlternativeJourneyService {

    public static class ConnectingOption {
        public final Train firstTrain;
        public final Train secondTrain;
        public final String firstDate;
        public final String secondDate;
        public final String fromCity;
        public final String viaCity;
        public final String toCity;
        public final LocalDateTime dep1;
        public final LocalDateTime arr1;
        public final LocalDateTime dep2;
        public final LocalDateTime arr2;
        public final long transferMinutes;
        public final long totalDurationMinutes;
        public final int avail1;
        public final int avail2;
        public final double fare1;
        public final double fare2;
        public final double totalFare;

        public ConnectingOption(Train firstTrain, Train secondTrain, String firstDate, String secondDate,
                                String fromCity, String viaCity, String toCity,
                                LocalDateTime dep1, LocalDateTime arr1, LocalDateTime dep2, LocalDateTime arr2,
                                long transferMinutes, long totalDurationMinutes, int avail1, int avail2,
                                double fare1, double fare2) {
            this.firstTrain = firstTrain;
            this.secondTrain = secondTrain;
            this.firstDate = firstDate;
            this.secondDate = secondDate;
            this.fromCity = fromCity;
            this.viaCity = viaCity;
            this.toCity = toCity;
            this.dep1 = dep1;
            this.arr1 = arr1;
            this.dep2 = dep2;
            this.arr2 = arr2;
            this.transferMinutes = transferMinutes;
            this.totalDurationMinutes = totalDurationMinutes;
            this.avail1 = avail1;
            this.avail2 = avail2;
            this.fare1 = fare1;
            this.fare2 = fare2;
            this.totalFare = fare1 + fare2;
        }
    }

    private final TrainService trainService;
    private final BookingService bookingService;
    private final TrainStatusService statusService;

    public AlternativeJourneyService(TrainService trainService, BookingService bookingService,
                                     TrainStatusService statusService) {
        this.trainService = trainService;
        this.bookingService = bookingService;
        this.statusService = statusService;
    }

    public List<ConnectingOption> searchConnectingOptions(String fromCity, String toCity, String travelDate,
                                                          String travelClass, List<BookingService.PassengerInput> passengers) {
        List<ConnectingOption> options = new ArrayList<>();
        if (fromCity == null || toCity == null || fromCity.trim().equalsIgnoreCase(toCity.trim())) {
            return options;
        }
        int groupSize = passengers.size();
        List<Train> allTrains = trainService.getAllTrains();

        for (Train t1 : allTrains) {
            if (!hasClass(t1, travelClass) || bookingService.isTrainCancelled(t1.getTrainNumber(), travelDate)) {
                continue;
            }
            Route r1 = t1.getRoute();
            int fromIdx = r1.getStopIndex(fromCity);
            if (fromIdx < 0) {
                continue;
            }
            int avail1 = bookingService.available(t1, travelDate, travelClass, false);
            if (avail1 < groupSize) {
                continue;
            }
            for (int i = fromIdx + 1; i < r1.getCities().size(); i++) {
                String viaCity = r1.getCities().get(i);
                if (viaCity.equalsIgnoreCase(toCity.trim())) {
                    continue;
                }
                LocalDateTime dep1 = JourneyMonitor.getExpectedStopTime(t1, travelDate, fromCity, false, statusService);
                LocalDateTime arr1 = JourneyMonitor.getExpectedStopTime(t1, travelDate, viaCity, true, statusService);
                if (dep1 == null || arr1 == null) {
                    continue;
                }
                LocalDate arrDate = arr1.toLocalDate();
                for (Train t2 : allTrains) {
                    if (t1.getTrainNumber().equals(t2.getTrainNumber()) || !hasClass(t2, travelClass)) {
                        continue;
                    }
                    Route r2 = t2.getRoute();
                    if (!r2.isCityBefore(viaCity, toCity)) {
                        continue;
                    }
                    for (int dayOffset = 0; dayOffset <= 1; dayOffset++) {
                        String date2 = arrDate.plusDays(dayOffset).toString();
                        if (bookingService.isTrainCancelled(t2.getTrainNumber(), date2)) {
                            continue;
                        }
                        int avail2 = bookingService.available(t2, date2, travelClass, false);
                        if (avail2 < groupSize) {
                            continue;
                        }
                        LocalDateTime dep2 = JourneyMonitor.getExpectedStopTime(t2, date2, viaCity, false, statusService);
                        LocalDateTime arr2 = JourneyMonitor.getExpectedStopTime(t2, date2, toCity, true, statusService);
                        if (dep2 == null || arr2 == null) {
                            continue;
                        }
                        long waitMins = Duration.between(arr1, dep2).toMinutes();
                        if (waitMins < JourneyMonitor.MIN_TRANSFER_MINUTES || waitMins > 720) {
                            continue;
                        }
                        long totalMins = Duration.between(dep1, arr2).toMinutes();
                        double f1 = RecoveryFareCalculator.calculateLegFare(t1, fromCity, viaCity, travelClass, passengers);
                        double f2 = RecoveryFareCalculator.calculateLegFare(t2, viaCity, toCity, travelClass, passengers);
                        options.add(new ConnectingOption(t1, t2, travelDate, date2, fromCity.trim(), viaCity, toCity.trim(),
                                dep1, arr1, dep2, arr2, waitMins, totalMins, avail1, avail2, f1, f2));
                    }
                }
            }
        }
        Collections.sort(options, (a, b) -> {
            if (a.totalDurationMinutes < b.totalDurationMinutes) {
                return -1;
            } else if (a.totalDurationMinutes > b.totalDurationMinutes) {
                return 1;
            } else if (a.totalFare < b.totalFare) {
                return -1;
            } else if (a.totalFare > b.totalFare) {
                return 1;
            }
            return 0;
        });
        return options;
    }

    public List<RecoveryPlan> findRecoveryPlans(String fromCity, String toCity, LocalDateTime earliestDeparture,
                                                String travelClass, List<BookingService.PassengerInput> passengers,
                                                String excludeTrainNumber) {
        List<RecoveryPlan> candidates = new ArrayList<>();
        if (fromCity == null || toCity == null || earliestDeparture == null || passengers == null || passengers.isEmpty()) {
            return candidates;
        }
        int groupSize = passengers.size();
        LocalDateTime searchLimit = earliestDeparture.plusHours(48);
        LocalDate startDate = earliestDeparture.toLocalDate();
        List<Train> allTrains = trainService.getAllTrains();

        // 1. Direct replacement trains within 48 hours
        for (int dayOffset = 0; dayOffset <= 2; dayOffset++) {
            String dateStr = startDate.plusDays(dayOffset).toString();
            for (Train t : allTrains) {
                if (excludeTrainNumber != null && excludeTrainNumber.equals(t.getTrainNumber())) {
                    continue;
                }
                if (!hasClass(t, travelClass) || bookingService.isTrainCancelled(t.getTrainNumber(), dateStr)) {
                    continue;
                }
                if (t.getRoute() == null || !t.getRoute().isCityBefore(fromCity, toCity)) {
                    continue;
                }
                int avail = bookingService.available(t, dateStr, travelClass, false);
                if (avail < groupSize) {
                    continue;
                }
                LocalDateTime dep = JourneyMonitor.getExpectedStopTime(t, dateStr, fromCity, false, statusService);
                LocalDateTime arr = JourneyMonitor.getExpectedStopTime(t, dateStr, toCity, true, statusService);
                if (dep == null || arr == null) {
                    continue;
                }
                if (dep.isBefore(earliestDeparture) || dep.isAfter(searchLimit)) {
                    continue;
                }
                long duration = Duration.between(dep, arr).toMinutes();
                double fare = RecoveryFareCalculator.calculateLegFare(t, fromCity, toCity, travelClass, passengers);
                candidates.add(new RecoveryPlan(t, null, dateStr, null, fromCity.trim(), null, toCity.trim(),
                        travelClass, dep, arr, duration, avail, fare));
            }
        }

        // 2. One-stop connecting replacement journeys within 48 hours
        for (int dayOffset = 0; dayOffset <= 1; dayOffset++) {
            String dateStr = startDate.plusDays(dayOffset).toString();
            List<ConnectingOption> twoLeg = searchConnectingOptions(fromCity, toCity, dateStr, travelClass, passengers);
            for (ConnectingOption opt : twoLeg) {
                if (excludeTrainNumber != null && (excludeTrainNumber.equals(opt.firstTrain.getTrainNumber())
                        || excludeTrainNumber.equals(opt.secondTrain.getTrainNumber()))) {
                    continue;
                }
                if (opt.dep1.isBefore(earliestDeparture) || opt.dep1.isAfter(searchLimit)) {
                    continue;
                }
                int seats = Math.min(opt.avail1, opt.avail2);
                candidates.add(new RecoveryPlan(opt.firstTrain, opt.secondTrain, opt.firstDate, opt.secondDate,
                        opt.fromCity, opt.viaCity, opt.toCity, travelClass, opt.dep1, opt.arr2,
                        opt.totalDurationMinutes, seats, opt.totalFare));
            }
        }

        return rankPlans(candidates);
    }

    private List<RecoveryPlan> rankPlans(List<RecoveryPlan> candidates) {
        List<RecoveryPlan> ranked = new ArrayList<>();
        if (candidates.isEmpty()) {
            return ranked;
        }
        HashSet<String> usedKeys = new HashSet<>();

        // Cheapest
        List<RecoveryPlan> byFare = new ArrayList<>(candidates);
        Collections.sort(byFare, (a, b) -> {
            if (a.totalFare < b.totalFare) {
                return -1;
            } else if (a.totalFare > b.totalFare) {
                return 1;
            } else if (a.totalDurationMinutes < b.totalDurationMinutes) {
                return -1;
            } else if (a.totalDurationMinutes > b.totalDurationMinutes) {
                return 1;
            }
            return 0;
        });
        RecoveryPlan cheapest = byFare.get(0);
        cheapest.category = "Cheapest";
        ranked.add(cheapest);
        usedKeys.add(cheapest.getUniqueKey());

        // Fastest (earliest arrival)
        List<RecoveryPlan> byArrival = new ArrayList<>(candidates);
        Collections.sort(byArrival, (a, b) -> {
            int cmp = a.arrivalTime.compareTo(b.arrivalTime);
            if (cmp != 0) {
                return cmp;
            }
            if (a.totalFare < b.totalFare) {
                return -1;
            } else if (a.totalFare > b.totalFare) {
                return 1;
            }
            return 0;
        });
        for (RecoveryPlan p : byArrival) {
            if (!usedKeys.contains(p.getUniqueKey())) {
                p.category = "Fastest";
                ranked.add(p);
                usedKeys.add(p.getUniqueKey());
                break;
            }
        }

        // Best Balance (simple normalized score of fare + duration)
        double minFare = byFare.get(0).totalFare;
        if (minFare < 1.0) {
            minFare = 1.0;
        }
        long minDur = candidates.get(0).totalDurationMinutes;
        for (RecoveryPlan plan : candidates) {
            if (plan.totalDurationMinutes < minDur) {
                minDur = plan.totalDurationMinutes;
            }
        }
        if (minDur < 1L) {
            minDur = 1L;
        }
        final double safeMinFare = minFare;
        final long safeMinDur = minDur;

        Iterator<RecoveryPlan> balanceIt = candidates.stream()
                .filter(p -> !usedKeys.contains(p.getUniqueKey()))
                .sorted((a, b) -> {
                    double scoreA = (a.totalFare / safeMinFare) + ((double) a.totalDurationMinutes / safeMinDur);
                    double scoreB = (b.totalFare / safeMinFare) + ((double) b.totalDurationMinutes / safeMinDur);
                    if (scoreA < scoreB) {
                        return -1;
                    } else if (scoreA > scoreB) {
                        return 1;
                    }
                    return 0;
                })
                .limit(1)
                .iterator();
        if (balanceIt.hasNext()) {
            RecoveryPlan best = balanceIt.next();
            best.category = "Best Balance";
            ranked.add(best);
        }

        return ranked;
    }

    private boolean hasClass(Train train, String travelClass) {
        if (train == null || travelClass == null) {
            return false;
        }
        for (Coach c : train.getCoaches()) {
            if (c.getTravelClass().equalsIgnoreCase(travelClass.trim())) {
                return true;
            }
        }
        return false;
    }
}
