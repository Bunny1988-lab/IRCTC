package com.irctc.harbin;

import com.irctc.aditya.DatabaseConnection;
import com.irctc.aditya.RecoveryFareCalculator;
import com.irctc.aditya.RecoveryPaymentService;
import com.irctc.divi.FoodOrder;
import com.irctc.divi.FoodRescheduleService;
import com.irctc.divi.JourneyMonitor;
import com.irctc.divi.TrainStatusService;
import com.irctc.jyot.AlternativeJourneyService;
import com.irctc.jyot.RecoveryPlan;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class ReplacementBookingService {

    private final BookingService bookingService;
    private final TrainStatusService statusService;
    private final RecoveryPaymentService recoveryPaymentService;
    private final ArrayList<ConnectingJourney> journeys = new ArrayList<>();
    private final HashSet<Integer> recoveringJourneys = new HashSet<>();
    private int nextDemoJourneyId = 1001;

    public ReplacementBookingService(BookingService bookingService, TrainStatusService statusService,
                                     RecoveryPaymentService recoveryPaymentService) {
        this.bookingService = bookingService;
        this.statusService = statusService;
        this.recoveryPaymentService = recoveryPaymentService;
        if (DatabaseConnection.enabled()) {
            loadConnectingJourneys();
        }
    }

    private void loadConnectingJourneys() {
        String sql = "SELECT * FROM connecting_journey ORDER BY journey_id";
        try (Connection c = DatabaseConnection.connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                ConnectingJourney cj = new ConnectingJourney(
                        rs.getInt("journey_id"),
                        rs.getString("username"),
                        rs.getString("first_pnr"),
                        rs.getString("second_pnr"),
                        rs.getString("journey_status"),
                        rs.getTimestamp("created_at").toString()
                );
                for (RecoveryPaymentService.RecoveryRecord rec : recoveryPaymentService.getAllRecords()) {
                    if (rec.journeyId == cj.getJourneyId() && !rec.replacementPnrs.isEmpty()) {
                        List<String> fullActive = new ArrayList<>();
                        if (!cj.getFirstPnr().equals(rec.replacementPnrs.get(0))) {
                            fullActive.add(cj.getFirstPnr());
                        }
                        fullActive.addAll(rec.replacementPnrs);
                        if (!fullActive.contains(cj.getSecondPnr())) {
                            fullActive.add(cj.getSecondPnr());
                        }
                        cj.setActivePnrs(fullActive);
                    }
                }
                journeys.add(cj);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot load connecting journeys: " + e.getMessage(), e);
        }
    }

    public ConnectingJourney bookConnectingJourney(String username,
            AlternativeJourneyService.ConnectingOption option, String travelClass,
            List<BookingService.PassengerInput> passengers, String paymentMethod)
            throws BookingService.BookingException {
        synchronized (bookingService) {
            if (bookingService.isTrainCancelled(option.firstTrain.getTrainNumber(), option.firstDate)
                    || bookingService.isTrainCancelled(option.secondTrain.getTrainNumber(), option.secondDate)) {
                throw new BookingService.BookingException("One of the selected trains is cancelled.");
            }
            int a1 = bookingService.available(option.firstTrain, option.firstDate, travelClass, false);
            int a2 = bookingService.available(option.secondTrain, option.secondDate, travelClass, false);
            if (a1 < passengers.size() || a2 < passengers.size()) {
                throw new BookingService.BookingException("Confirmed seats are no longer available for the complete group.");
            }

            if (DatabaseConnection.enabled()) {
                try (Connection conn = DatabaseConnection.connect()) {
                    conn.setAutoCommit(false);
                    Ticket t1 = null;
                    Ticket t2 = null;
                    try {
                        t1 = bookingService.bookConfirmedForRailRescue(conn, username, option.firstTrain.getTrainNumber(),
                                travelClass, option.firstDate, option.fromCity, option.viaCity, passengers, paymentMethod, true);
                        t2 = bookingService.bookConfirmedForRailRescue(conn, username, option.secondTrain.getTrainNumber(),
                                travelClass, option.secondDate, option.viaCity, option.toCity, passengers, paymentMethod, true);
                        ConnectingJourney cj = saveConnectingJourney(conn, username, t1.getBooking().getPnr(),
                                t2.getBooking().getPnr(), "SAFE");
                        conn.commit();
                        journeys.add(cj);
                        return cj;
                    } catch (Exception e) {
                        conn.rollback();
                        if (t1 != null) bookingService.rollbackNewBooking(t1.getBooking());
                        if (t2 != null) bookingService.rollbackNewBooking(t2.getBooking());
                        if (e instanceof BookingService.BookingException) {
                            throw (BookingService.BookingException) e;
                        }
                        throw new BookingService.BookingException("Connecting booking failed: " + e.getMessage());
                    }
                } catch (SQLException e) {
                    throw new BookingService.BookingException("Database connection failed: " + e.getMessage());
                }
            } else {
                Ticket t1 = null;
                Ticket t2 = null;
                try {
                    t1 = bookingService.bookConfirmedForRailRescue(null, username, option.firstTrain.getTrainNumber(),
                            travelClass, option.firstDate, option.fromCity, option.viaCity, passengers, paymentMethod, true);
                    t2 = bookingService.bookConfirmedForRailRescue(null, username, option.secondTrain.getTrainNumber(),
                            travelClass, option.secondDate, option.viaCity, option.toCity, passengers, paymentMethod, true);
                    return saveConnectingJourney(null, username, t1.getBooking().getPnr(), t2.getBooking().getPnr(), "SAFE");
                } catch (Exception e) {
                    if (t1 != null) bookingService.rollbackNewBooking(t1.getBooking());
                    if (t2 != null) bookingService.rollbackNewBooking(t2.getBooking());
                    if (e instanceof BookingService.BookingException) {
                        throw (BookingService.BookingException) e;
                    }
                    throw new BookingService.BookingException("Connecting booking failed: " + e.getMessage());
                }
            }
        }
    }

    public synchronized ConnectingJourney linkExistingPnrs(String username, String firstPnr, String secondPnr)
            throws BookingService.BookingException {
        Booking first = bookingService.getPnrStatus(firstPnr);
        Booking second = bookingService.getPnrStatus(secondPnr);
        ConnectingJourney.validateLink(username, first, second, bookingService, statusService);

        for (ConnectingJourney j : journeys) {
            if ("CANCELLED".equalsIgnoreCase(j.getJourneyStatus())) {
                continue;
            }
            if (j.getFirstPnr().equals(first.getPnr()) || j.getSecondPnr().equals(first.getPnr())
                    || j.getFirstPnr().equals(second.getPnr()) || j.getSecondPnr().equals(second.getPnr())) {
                throw new BookingService.BookingException("One of the PNRs is already linked to an active connecting journey.");
            }
        }
        String status = JourneyMonitor.evaluatePairStatus(first, second, bookingService, statusService);
        return saveConnectingJourney(null, username, first.getPnr(), second.getPnr(), status);
    }

    private ConnectingJourney saveConnectingJourney(Connection externalConn, String username,
            String firstPnr, String secondPnr, String status) throws BookingService.BookingException {
        ConnectingJourney journey = new ConnectingJourney(0, username, firstPnr, secondPnr, status,
                LocalDateTime.now().toString());
        if (DatabaseConnection.enabled()) {
            String sql = "INSERT INTO connecting_journey(username, first_pnr, second_pnr, journey_status) VALUES (?, ?, ?, ?)";
            try {
                if (externalConn != null) {
                    try (PreparedStatement st = externalConn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        st.setString(1, username.toLowerCase());
                        st.setString(2, firstPnr);
                        st.setString(3, secondPnr);
                        st.setString(4, status);
                        st.executeUpdate();
                        try (ResultSet keys = st.getGeneratedKeys()) {
                            if (keys.next()) {
                                journey.setJourneyId(keys.getInt(1));
                            }
                        }
                    }
                } else {
                    try (Connection c = DatabaseConnection.connect();
                         PreparedStatement st = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                        st.setString(1, username.toLowerCase());
                        st.setString(2, firstPnr);
                        st.setString(3, secondPnr);
                        st.setString(4, status);
                        st.executeUpdate();
                        try (ResultSet keys = st.getGeneratedKeys()) {
                            if (keys.next()) {
                                journey.setJourneyId(keys.getInt(1));
                            }
                        }
                    }
                }
            } catch (SQLException e) {
                throw new BookingService.BookingException("Database error saving connecting journey: " + e.getMessage());
            }
        } else {
            journey.setJourneyId(nextDemoJourneyId++);
        }
        if (externalConn == null) {
            journeys.add(journey);
        }
        return journey;
    }

    public Booking identifyAffectedLeg(ConnectingJourney journey) {
        if (journey == null) {
            return null;
        }
        Booking first = bookingService.getPnrStatus(journey.getFirstPnr());
        Booking second = bookingService.getPnrStatus(journey.getSecondPnr());
        if (first == null || second == null) {
            return null;
        }
        boolean leg1Cancelled = bookingService.isTrainCancelled(first.getTrain().getTrainNumber(), first.getTravelDate())
                || "CANCELLED".equalsIgnoreCase(first.getStatus());
        if (leg1Cancelled) {
            return first;
        }
        return second;
    }

    public List<Booking> identifyAffectedLegs(ConnectingJourney journey, RecoveryPlan plan) {
        List<Booking> affected = new ArrayList<>();
        if (journey == null || plan == null) {
            return affected;
        }
        Booking first = bookingService.getPnrStatus(journey.getFirstPnr());
        Booking second = bookingService.getPnrStatus(journey.getSecondPnr());
        if (first == null || second == null) {
            return affected;
        }
        boolean coversFromStart = plan.fromCity.equalsIgnoreCase(first.getSourceCity());
        boolean coversToEnd = plan.toCity.equalsIgnoreCase(second.getDestinationCity());
        if (coversFromStart && coversToEnd && !first.getPnr().equals(second.getPnr())) {
            affected.add(first);
            affected.add(second);
        } else if (coversFromStart) {
            affected.add(first);
        } else {
            affected.add(second);
        }
        return affected;
    }

    public RecoveryFareCalculator.FareBreakdown calculateRecoveryBreakdown(ConnectingJourney journey, RecoveryPlan plan) {
        List<Booking> legs = identifyAffectedLegs(journey, plan);
        double originalFare = 0.0;
        double eligibleRefund = 0.0;
        for (Booking b : legs) {
            originalFare += b.getTotalFare();
            eligibleRefund += RecoveryFareCalculator.calculateEligibleRefund(b);
        }
        return new RecoveryFareCalculator.FareBreakdown(originalFare, eligibleRefund, plan.totalFare);
    }

    public RecoveryPaymentService.RecoveryRecord executeRecovery(ConnectingJourney journey, RecoveryPlan plan,
                                                                 String paymentMethod) throws BookingService.BookingException {
        if (journey == null || plan == null) {
            throw new BookingService.BookingException("Invalid journey or recovery plan.");
        }
        synchronized (this) {
            if (recoveringJourneys.contains(journey.getJourneyId())) {
                throw new BookingService.BookingException("Recovery is already in progress for Journey ID " + journey.getJourneyId());
            }
            if ("RECOVERED".equalsIgnoreCase(JourneyMonitor.evaluateJourneyStatus(journey, bookingService, statusService))) {
                throw new BookingService.BookingException("Journey ID " + journey.getJourneyId() + " is already recovered.");
            }
            recoveringJourneys.add(journey.getJourneyId());
        }

        try {
            synchronized (bookingService) {
                Booking first = bookingService.getPnrStatus(journey.getFirstPnr());
                Booking second = bookingService.getPnrStatus(journey.getSecondPnr());
                String liveStatus = JourneyMonitor.evaluateJourneyStatus(journey, bookingService, statusService);
                if (!"DISRUPTED".equals(liveStatus) && !"AT RISK".equals(liveStatus)) {
                    throw new BookingService.BookingException("Journey ID " + journey.getJourneyId() + " is not disrupted.");
                }

                List<Booking> affectedLegs = identifyAffectedLegs(journey, plan);
                if (affectedLegs.isEmpty()) {
                    throw new BookingService.BookingException("No affected legs found for recovery.");
                }
                Booking primaryAffected = affectedLegs.get(0);
                if (recoveryPaymentService.isAlreadySettled(primaryAffected.getPnr())) {
                    throw new BookingService.BookingException("Affected booking is already settled.");
                }

                // Recheck replacement availability & cancellation immediately before confirming
                List<BookingService.PassengerInput> passengers = primaryAffected.getPassengers();
                if (bookingService.isTrainCancelled(plan.firstTrain.getTrainNumber(), plan.firstTravelDate)
                        || bookingService.available(plan.firstTrain, plan.firstTravelDate, plan.travelClass, false) < passengers.size()) {
                    throw new BookingService.BookingException("Replacement train " + plan.firstTrain.getTrainNumber() + " no longer has confirmed seats.");
                }
                if (!plan.isDirect()) {
                    if (bookingService.isTrainCancelled(plan.secondTrain.getTrainNumber(), plan.secondTravelDate)
                            || bookingService.available(plan.secondTrain, plan.secondTravelDate, plan.travelClass, false) < passengers.size()) {
                        throw new BookingService.BookingException("Connecting replacement train " + plan.secondTrain.getTrainNumber() + " no longer has confirmed seats.");
                    }
                }
                // If preserving second leg, verify replacement first leg reaches before second leg departs
                if (affectedLegs.size() == 1 && primaryAffected == first && !first.getPnr().equals(second.getPnr())) {
                    boolean secCancelled = bookingService.isTrainCancelled(second.getTrain().getTrainNumber(), second.getTravelDate())
                            || "CANCELLED".equalsIgnoreCase(second.getStatus());
                    LocalDateTime dep2 = JourneyMonitor.getExpectedStopTime(second.getTrain(), second.getTravelDate(),
                            second.getSourceCity(), false, statusService);
                    if (secCancelled || dep2 == null || plan.arrivalTime.plusMinutes(JourneyMonitor.MIN_TRANSFER_MINUTES).isAfter(dep2)) {
                        throw new BookingService.BookingException("Replacement first leg cannot reach the preserved second train in time.");
                    }
                }

                RecoveryFareCalculator.FareBreakdown breakdown = calculateRecoveryBreakdown(journey, plan);
                String settleMethod = (paymentMethod == null || paymentMethod.trim().isEmpty()) ? "UPI" : paymentMethod.trim().toUpperCase();
                boolean hadExistingRefund = bookingService.payments.isRefunded(primaryAffected.getPnr());

                // Snapshot original state for complete rollback
                List<String> oldStatuses = new ArrayList<>();
                List<List<Seat>> oldSeatsList = new ArrayList<>();
                for (Booking b : affectedLegs) {
                    oldStatuses.add(b.getStatus());
                    oldSeatsList.add(new ArrayList<>(b.getAllocatedSeats()));
                }
                String oldFirstPnr = journey.getFirstPnr();
                String oldSecondPnr = journey.getSecondPnr();
                String oldJourneyStatus = journey.getJourneyStatus();
                List<String> oldActivePnrs = journey.getActivePnrs();
                List<Ticket> createdTickets = new ArrayList<>();
                List<FoodOrder> migratedOrders = new ArrayList<>();
                List<String> migratedFromPnrs = new ArrayList<>();

                Connection conn = null;
                try {
                    if (DatabaseConnection.enabled()) {
                        conn = DatabaseConnection.connect();
                        conn.setAutoCommit(false);
                    }

                    // 1. Financial settlement (difference or excess refund only; never double-charge)
                    recoveryPaymentService.settle(conn, primaryAffected.getPnr(), breakdown, settleMethod);

                    // 2. Allocate confirmed replacement seats WITHOUT charging full fare again
                    List<String> replacementPnrs = new ArrayList<>();
                    String viaOrTo = plan.isDirect() ? plan.toCity : plan.viaCity;
                    Ticket r1 = bookingService.bookConfirmedForRailRescue(conn, journey.getUsername(),
                            plan.firstTrain.getTrainNumber(), plan.travelClass, plan.firstTravelDate,
                            plan.fromCity, viaOrTo, passengers, settleMethod, false);
                    createdTickets.add(r1);
                    replacementPnrs.add(r1.getBooking().getPnr());

                    if (!plan.isDirect()) {
                        Ticket r2 = bookingService.bookConfirmedForRailRescue(conn, journey.getUsername(),
                                plan.secondTrain.getTrainNumber(), plan.travelClass, plan.secondTravelDate,
                                plan.viaCity, plan.toCity, passengers, settleMethod, false);
                        createdTickets.add(r2);
                        replacementPnrs.add(r2.getBooking().getPnr());
                    }

                    // 3. Mark affected non-cancelled bookings as REPLACED & migrate eligible food orders
                    for (Booking leg : affectedLegs) {
                        if (!"CANCELLED".equalsIgnoreCase(leg.getStatus())) {
                            bookingService.markReplaced(conn, leg);
                        }
                        List<FoodOrder> moved = FoodRescheduleService.migrateOrders(
                                conn, bookingService.food, leg.getPnr(), replacementPnrs.get(0), true);
                        for (FoodOrder fo : moved) {
                            migratedOrders.add(fo);
                            migratedFromPnrs.add(leg.getPnr());
                        }
                    }

                    // 4. Update ConnectingJourney PNRs and status accurately (track every active leg)
                    List<String> updatedActive = new ArrayList<>();
                    if (affectedLegs.size() == 2) {
                        updatedActive.addAll(replacementPnrs);
                        journey.setFirstPnr(replacementPnrs.get(0));
                        journey.setSecondPnr(replacementPnrs.get(replacementPnrs.size() - 1));
                    } else if (primaryAffected == first) {
                        updatedActive.addAll(replacementPnrs);
                        if (!first.getPnr().equals(second.getPnr())) {
                            updatedActive.add(second.getPnr());
                        }
                        journey.setFirstPnr(replacementPnrs.get(0));
                    } else {
                        updatedActive.add(first.getPnr());
                        updatedActive.addAll(replacementPnrs);
                        journey.setSecondPnr(replacementPnrs.get(replacementPnrs.size() - 1));
                    }
                    journey.setActivePnrs(updatedActive);
                    journey.setJourneyStatus("RECOVERED");

                    if (conn != null) {
                        try (PreparedStatement ust = conn.prepareStatement(
                                "UPDATE connecting_journey SET first_pnr = ?, second_pnr = ?, journey_status = ? WHERE journey_id = ?")) {
                            ust.setString(1, journey.getFirstPnr());
                            ust.setString(2, journey.getSecondPnr());
                            ust.setString(3, "RECOVERED");
                            ust.setInt(4, journey.getJourneyId());
                            ust.executeUpdate();
                        }
                    }

                    String reason = JourneyMonitor.buildDisruptionReason(first, second, bookingService, statusService);
                    RecoveryPaymentService.RecoveryRecord rec = recoveryPaymentService.saveRecoveryRecord(
                            conn, journey.getJourneyId(), primaryAffected.getPnr(), reason, breakdown, replacementPnrs);

                    if (conn != null) {
                        conn.commit();
                    }
                    recoveryPaymentService.commitRecoveryRecord(rec, primaryAffected.getPnr());
                    bookingService.promoteWaitingListAfterRecovery(affectedLegs);
                    return rec;
                } catch (Exception e) {
                    if (conn != null) {
                        try {
                            conn.rollback();
                        } catch (SQLException ignored) {
                        }
                    }
                    // Complete in-memory rollback
                    recoveryPaymentService.rollbackSettlement(primaryAffected.getPnr(), hadExistingRefund);
                    for (Ticket t : createdTickets) {
                        bookingService.rollbackNewBooking(t.getBooking());
                    }
                    for (int i = 0; i < affectedLegs.size(); i++) {
                        bookingService.restoreReplacedBooking(affectedLegs.get(i), oldSeatsList.get(i), oldStatuses.get(i));
                    }
                    for (int i = 0; i < migratedOrders.size(); i++) {
                        migratedOrders.get(i).pnr = migratedFromPnrs.get(i);
                    }
                    journey.setFirstPnr(oldFirstPnr);
                    journey.setSecondPnr(oldSecondPnr);
                    journey.setJourneyStatus(oldJourneyStatus);
                    journey.setActivePnrs(oldActivePnrs);

                    if (e instanceof BookingService.BookingException) {
                        throw (BookingService.BookingException) e;
                    }
                    throw new BookingService.BookingException("Recovery failed and was rolled back: " + e.getMessage());
                } finally {
                    if (conn != null) {
                        try {
                            conn.close();
                        } catch (SQLException ignored) {
                        }
                    }
                }
            }
        } finally {
            synchronized (this) {
                recoveringJourneys.remove(journey.getJourneyId());
            }
        }
    }

    public synchronized List<ConnectingJourney> getJourneysForUser(String username) {
        List<ConnectingJourney> list = new ArrayList<>();
        for (ConnectingJourney j : journeys) {
            if (j.getUsername().equalsIgnoreCase(username)) {
                list.add(j);
            }
        }
        return list;
    }

    public synchronized List<ConnectingJourney> getAllJourneys() {
        return new ArrayList<>(journeys);
    }

    public synchronized ConnectingJourney getJourneyById(int journeyId) {
        for (ConnectingJourney j : journeys) {
            if (j.getJourneyId() == journeyId) {
                return j;
            }
        }
        return null;
    }
}
