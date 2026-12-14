package com.irctc.harbin;

import com.irctc.divi.FoodService;
import com.irctc.jyot.WaitingListEntry;
import com.irctc.jyot.WaitingListService;
import com.irctc.aditya.TicketFile;
import com.irctc.aditya.PaymentService;
import com.irctc.aditya.ConsoleUtil;
import com.irctc.aditya.FareCalculator;
import com.irctc.aditya.InMemoryDataStore;
import com.irctc.aditya.InputValidator;
import com.irctc.aditya.PnrGenerator;
import com.irctc.divi.Passenger;
import com.irctc.divi.User;
import com.irctc.jyot.Route;
import com.irctc.jyot.Train;
import java.util.ArrayList;
import java.util.List;

public class BookingService {
    private final InMemoryDataStore dataStore;
    private final DateSeatInventory inventory=new DateSeatInventory();
    private final java.util.HashSet<String> cancelledTrains=new java.util.HashSet<>();
    private final com.irctc.jyot.WaitingListService waiting=new com.irctc.jyot.WaitingListService();
    public final com.irctc.aditya.PaymentService payments=new com.irctc.aditya.PaymentService();
    public final com.irctc.divi.FoodService food=new com.irctc.divi.FoodService();
    public static class BookingException extends Exception {
        public BookingException(String message) {
            super(message);
        }
    }

    public static class PassengerInput {
        private String name;
        private int age;
        private String gender;
        private String preference="ANY";
        public PassengerInput(String name, int age, String gender) {
            this.name = name;
            this.age = age;
            this.gender = gender;
        }
        public String getName() {
            return name;
        }
        public int getAge() {
            return age;
        }
        public String getGender() {
            return gender;
        }
        public void setPreference(String preference) {
            this.preference=preference;
        }
        public String getPreference() {
            return preference;
        }
    }

    public BookingService(InMemoryDataStore dataStore) {
        this.dataStore = dataStore;
        food.setPayments(payments);
        if (com.irctc.aditya.DatabaseConnection.enabled()) {
            try {
                TicketFile files = new TicketFile();
                files.restoreBookings(dataStore, inventory, waiting);
                cancelledTrains.addAll(files.loadCancelledTrains());
                return;
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Cannot restore reservations: " + e.getMessage(), e);
            }
        }
        for (Booking b : dataStore.getAllBookings()) {
            if (!b.getStatus().equals("CONFIRMED")) continue;
            ArrayList<String> names=new ArrayList<>();
            for (Seat s:b.getAllocatedSeats()) {
                names.add(s.getPassengerName());
                s.release();
            }
            b.getAllocatedSeats().clear();
            ArrayList<Seat> seats=inventory.seats(b.getTrain(),b.getTravelDate(),b.getTravelClass(),false);
            int index=0;
            for (Seat s:seats) {
                if (index>=names.size()) break;
                if (!s.isBooked()) {
                    s.book(names.get(index));
                    b.addAllocatedSeat(s);
                    index++;
                }
            }
            payments.pay(b.getPnr(), "UPI", b.getTotalFare());
        }
    }

    public Ticket bookTicket(String username, String trainNumber, String travelClass,
    String travelDate, String fromCity, String toCity,
    List<PassengerInput> passengers) throws BookingException {
        return bookTicket(username, trainNumber, travelClass, travelDate, fromCity, toCity, passengers, false, "UPI");
    }

    public synchronized Ticket bookTicket(String username,String trainNumber,String travelClass,String travelDate,String fromCity,String toCity,List<PassengerInput> passengers,boolean tatkal,String method) throws BookingException {
        return bookTicket(null, username, trainNumber, travelClass, travelDate, fromCity, toCity, passengers, tatkal, method, true);
    }

    public synchronized Ticket bookTicket(java.sql.Connection conn, String username, String trainNumber,
            String travelClass, String travelDate, String fromCity, String toCity,
            List<PassengerInput> passengers, boolean tatkal, String method, boolean collectPayment) throws BookingException {
        try {
            InputValidator.validateTravelDate(travelDate);
        } catch (InputValidator.ValidationException e) {
            throw new BookingException(e.getMessage());
        }
        if (passengers == null || passengers.isEmpty()) {
            throw new BookingException("At least one passenger must be specified for booking.");
        }
        if (passengers.size() > 6) {
            throw new BookingException("Maximum 6 passengers allowed per booking transaction.");
        }
        travelClass=travelClass.trim().toUpperCase();
        travelDate=travelDate.trim();
        if (dataStore.getUser(username)==null) throw new BookingException("Unknown passenger account.");
        for (PassengerInput passenger : passengers) {
            try {
                InputValidator.validatePassengerName(passenger.getName());
                InputValidator.validateAge(passenger.getAge());
                InputValidator.validateGender(passenger.getGender());
                passenger.setPreference(InputValidator.validateBerthPreference(passenger.getPreference()));
            } catch (InputValidator.ValidationException e) {
                throw new BookingException(e.getMessage());
            }
        }
        if (method == null || !(method.trim().equalsIgnoreCase("CARD") || method.trim().equalsIgnoreCase("UPI")))
        throw new BookingException("Invalid payment method. Only UPI and CARD are accepted.");
        Train train = dataStore.getTrain(trainNumber);
        if (train == null || cancelledTrains.contains(trainNumber+":"+travelDate)) {
            throw new BookingException("Train number " + trainNumber + " not found.");
        }
        Route route = train.getRoute();
        if (route == null || !route.isCityBefore(fromCity, toCity)) {
            throw new BookingException(
            "Train " + trainNumber + " does not run from "
            + fromCity + " to " + toCity + " in sequence."
            );
        }
        double distanceKm = route.getDistanceBetween(fromCity, toCity);
        double totalFare = 0.0;
        for (PassengerInput p : passengers) {
            totalFare += FareCalculator.calculateFare(travelClass, distanceKm, p.getAge());
        }
        if(tatkal) totalFare += 100 * passengers.size();
        List<Seat> allocated = new ArrayList<>();
        List<Seat> free = new ArrayList<>();
        boolean validClass=false;
        for(Coach c:train.getCoaches()) if(c.getTravelClass().equalsIgnoreCase(travelClass)) validClass=true;
        if(!validClass) throw new BookingException("Invalid travel class");
        for(Seat seat:inventory.seats(train,travelDate,travelClass,tatkal)) if(!seat.isBooked()) free.add(seat);
        if(free.size()>=passengers.size() && !waiting.hasWaiting(train,travelDate,travelClass,tatkal)) {
            for (PassengerInput passenger : passengers) {
                Seat chosen=free.get(0);
                for (Seat seat : free) if (seat.getBerthType().equalsIgnoreCase(passenger.getPreference())) {
                    chosen=seat;
                    break;
                }
                chosen.book(passenger.getName());
                allocated.add(chosen);
                free.remove(chosen);
            }
        }
        String pnr = PnrGenerator.generatePnr();
        while (dataStore.getBooking(pnr) != null) {
            pnr = PnrGenerator.generatePnr();
        }
        Booking booking = new Booking(
        pnr, username, train, travelClass, travelDate,
        fromCity, toCity, totalFare, allocated.isEmpty()?"WAITING":"CONFIRMED"
        );
        booking.setTatkal(tatkal);
        booking.getPassengers().addAll(passengers);
        for (int i = 0; i < allocated.size(); i++) {
            booking.addAllocatedSeat(allocated.get(i));
        }
        dataStore.addBooking(booking);
        if (collectPayment) {
            payments.pay(conn, pnr, method, totalFare);
        } else {
            payments.recordTransferredPayment(conn, pnr, method, totalFare);
        }
        if(allocated.isEmpty()) waiting.add(new com.irctc.jyot.WaitingListEntry(booking,passengers,tatkal));
        User user = dataStore.getUser(username);
        if (user instanceof Passenger) {
            ((Passenger) user).addPnr(pnr);
        }
        if (conn != null) {
            try {
                new TicketFile().saveBookingRecord(conn, booking);
            } catch (java.sql.SQLException e) {
                throw new BookingException("Database booking save failed: " + e.getMessage());
            }
        } else {
            new TicketFile().syncBookingRecords(dataStore.getAllBookings());
        }
        String ticketId = "TKT-" + pnr.substring(0, 6);
        return new Ticket(ticketId, booking);
    }

    public synchronized boolean cancelTicket(String pnr) throws BookingException {
        return cancelTicket(pnr,true);
    }

    private boolean cancelTicket(String pnr,boolean refundNow) throws BookingException {
        if (pnr == null || pnr.trim().isEmpty()) {
            throw new BookingException("PNR cannot be empty.");
        }
        Booking booking = dataStore.getBooking(pnr.trim());
        if (booking == null) {
            throw new BookingException("No booking found with PNR: " + pnr);
        }
        if ("CANCELLED".equalsIgnoreCase(booking.getStatus())) {
            throw new BookingException("Booking with PNR " + pnr + " is already CANCELLED.");
        }
        if ("REPLACED".equalsIgnoreCase(booking.getStatus())) {
            throw new BookingException("Booking with PNR " + pnr + " was already REPLACED by RailRescue and cannot be cancelled.");
        }
        for (Seat seat : booking.getAllocatedSeats()) {
            seat.release();
        }
        booking.getAllocatedSeats().clear();
        booking.setStatus("CANCELLED");
        waiting.remove(pnr);
        if (refundNow) payments.refund(pnr);
        waiting.confirm(inventory);
        new TicketFile().syncBookingRecords(dataStore.getAllBookings());
        return true;
    }

    public Booking getPnrStatus(String pnr) {
        if (pnr == null) return null;
        return dataStore.getBooking(pnr.trim());
    }

    public List<Booking> getBookingsByUser(String username) {
        List<Booking> userBookings = new ArrayList<>();
        if (username == null) return userBookings;
        for (Booking b : dataStore.getAllBookings()) {
            if (username.equalsIgnoreCase(b.getBookedByUsername())) {
                userBookings.add(b);
            }
        }
        return userBookings;
    }

    public List<Booking> getAllBookings() {
        return new ArrayList<>(dataStore.getAllBookings());
    }

    public synchronized int available(Train train,String date,String type,boolean tatkal) {
        int count=0;
        if (cancelledTrains.contains(train.getTrainNumber()+":"+date)) return 0;
        for (Seat seat:inventory.seats(train,date,type.toUpperCase(),tatkal)) if (!seat.isBooked()) count++;
        return count;
    }

    public synchronized boolean isTrainCancelled(String trainNumber, String date) {
        if (trainNumber == null || date == null) return false;
        return cancelledTrains.contains(trainNumber.trim() + ":" + date.trim());
    }

    public synchronized void markReplaced(java.sql.Connection conn, Booking booking) throws BookingException {
        if (booking == null) {
            return;
        }
        for (Seat seat : booking.getAllocatedSeats()) {
            seat.release();
        }
        booking.getAllocatedSeats().clear();
        booking.setStatus("REPLACED");
        waiting.remove(booking.getPnr());
        if (conn != null) {
            try {
                new TicketFile().saveBookingRecord(conn, booking);
            } catch (java.sql.SQLException e) {
                throw new BookingException("Database booking update failed: " + e.getMessage());
            }
        } else {
            new TicketFile().syncBookingRecords(dataStore.getAllBookings());
        }
    }

    public synchronized void promoteWaitingListAfterRecovery(List<Booking> replacedLegs) {
        if (replacedLegs == null || replacedLegs.isEmpty()) {
            return;
        }
        boolean anyActiveTrain = false;
        for (Booking leg : replacedLegs) {
            if (leg != null && !isTrainCancelled(leg.getTrain().getTrainNumber(), leg.getTravelDate())) {
                anyActiveTrain = true;
                break;
            }
        }
        if (!anyActiveTrain) {
            return;
        }
        waiting.confirm(inventory);
        new TicketFile().syncBookingRecords(dataStore.getAllBookings());
    }

    public synchronized void restoreReplacedBooking(Booking booking, List<Seat> previousSeats, String previousStatus) {
        if (booking == null) {
            return;
        }
        booking.getAllocatedSeats().clear();
        if (previousSeats != null) {
            for (int i = 0; i < previousSeats.size(); i++) {
                Seat s = previousSeats.get(i);
                String paxName = i < booking.getPassengers().size() ? booking.getPassengers().get(i).getName() : "Passenger";
                s.book(paxName);
                booking.addAllocatedSeat(s);
            }
        }
        booking.setStatus(previousStatus);
    }

    public synchronized void rollbackNewBooking(Booking booking) {
        if (booking == null) {
            return;
        }
        for (Seat seat : booking.getAllocatedSeats()) {
            seat.release();
        }
        booking.getAllocatedSeats().clear();
        waiting.remove(booking.getPnr());
        dataStore.removeBooking(booking.getPnr());
        payments.rollbackInMemoryPayment(booking.getPnr());
        User user = dataStore.getUser(booking.getBookedByUsername());
        if (user instanceof Passenger) {
            ((Passenger) user).removePnr(booking.getPnr());
        }
    }

    public synchronized Ticket bookConfirmedForRailRescue(java.sql.Connection conn, String username,
            String trainNumber, String travelClass, String travelDate, String fromCity, String toCity,
            List<PassengerInput> passengers, String paymentMethod, boolean collectPayment) throws BookingException {
        if (isTrainCancelled(trainNumber, travelDate)) {
            throw new BookingException("Train " + trainNumber + " is cancelled on " + travelDate);
        }
        if (available(dataStore.getTrain(trainNumber), travelDate, travelClass, false) < passengers.size()) {
            throw new BookingException("Confirmed seats not available for all passengers on train " + trainNumber);
        }
        Ticket ticket = bookTicket(conn, username, trainNumber, travelClass, travelDate, fromCity, toCity,
                passengers, false, paymentMethod, collectPayment);
        if (!"CONFIRMED".equalsIgnoreCase(ticket.getBooking().getStatus())) {
            rollbackNewBooking(ticket.getBooking());
            throw new BookingException("Confirmed seats could not be allocated on train " + trainNumber);
        }
        return ticket;
    }

    public int quotaSeats(Train train, String type, boolean tatkal) {
        int count = 0;
        for (Coach coach : train.getCoaches()) {
            if (coach.getTravelClass().equalsIgnoreCase(type)) {
                for (int i = 1; i <= coach.getTotalSeatCount(); i++) {
                    if ((i % 5 == 0) == tatkal) count++;
                }
            }
        }
        return count;
    }

    public synchronized int waitingPosition(String pnr) {
        return waiting.position(pnr);
    }

    public synchronized void cancelTrain(String train,String date) throws BookingException {
        if(dataStore.getTrain(train)==null) throw new BookingException("Train not found.");
        try {
            new TicketFile().saveCancelledTrain(train, date);
        } catch (java.sql.SQLException e) {
            throw new BookingException("Cannot save train cancellation: " + e.getMessage());
        }
        cancelledTrains.add(train+":"+date);
        for (Booking b:getAllBookings()) {
            if (b.getTrain().getTrainNumber().equals(train) && b.getTravelDate().equals(date) && !b.getStatus().equals("CANCELLED")) waiting.remove(b.getPnr());
        }
        ArrayList<String> refunds=new ArrayList<>();
        for (Booking b:getAllBookings()) {
            if (b.getTrain().getTrainNumber().equals(train) && b.getTravelDate().equals(date) && !b.getStatus().equals("CANCELLED")) {
                cancelTicket(b.getPnr(),false);
                food.cancelForTrainCancellation(b.getPnr());
                refunds.add(b.getPnr());
            }
        }
        payments.refundAll(refunds);
    }
}
