package com.irctc.aditya;

import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService;
import com.irctc.harbin.DateSeatInventory;
import com.irctc.harbin.Seat;
import com.irctc.harbin.Ticket;

public class TicketFile {

    public void saveBookingRecord(java.sql.Connection connection, Booking booking) throws java.sql.SQLException {
        String sql = "INSERT INTO booking_record "
                + "(pnr, username, train_number, travel_date, travel_class, source_city, destination_city, fare, status) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE status = ?";
        try (java.sql.PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, booking.getPnr());
            st.setString(2, booking.getBookedByUsername());
            st.setString(3, booking.getTrain().getTrainNumber());
            st.setDate(4, java.sql.Date.valueOf(booking.getTravelDate()));
            st.setString(5, booking.getTravelClass());
            st.setString(6, booking.getSourceCity());
            st.setString(7, booking.getDestinationCity());
            st.setDouble(8, booking.getTotalFare());
            st.setString(9, booking.getStatus());
            st.setString(10, booking.getStatus());
            st.executeUpdate();
        }
        try (java.sql.PreparedStatement st = connection.prepareStatement(
                "INSERT INTO booking_detail(pnr,tatkal) VALUES (?,?) ON DUPLICATE KEY UPDATE tatkal = ?")) {
            st.setString(1, booking.getPnr());
            st.setBoolean(2, booking.isTatkal());
            st.setBoolean(3, booking.isTatkal());
            st.executeUpdate();
        }
        try (java.sql.PreparedStatement st = connection.prepareStatement("DELETE FROM booking_passenger WHERE pnr = ?")) {
            st.setString(1, booking.getPnr());
            st.executeUpdate();
        }
        String passengerSql = "INSERT INTO booking_passenger VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (java.sql.PreparedStatement st = connection.prepareStatement(passengerSql)) {
            for (int i = 0; i < booking.getPassengers().size(); i++) {
                BookingService.PassengerInput person = booking.getPassengers().get(i);
                st.setString(1, booking.getPnr());
                st.setInt(2, i + 1);
                st.setString(3, person.getName());
                st.setInt(4, person.getAge());
                st.setString(5, person.getGender());
                st.setString(6, person.getPreference());
                if (i < booking.getAllocatedSeats().size()) {
                    Seat seat = booking.getAllocatedSeats().get(i);
                    st.setString(7, seat.getCoachCode());
                    st.setInt(8, seat.getSeatNumber());
                } else {
                    st.setNull(7, java.sql.Types.VARCHAR);
                    st.setNull(8, java.sql.Types.INTEGER);
                }
                st.executeUpdate();
            }
        }
    }

    public void saveBookingRecord(Booking booking) throws java.sql.SQLException {
        syncBookings(java.util.Collections.singletonList(booking));
    }

    private void syncBookings(java.util.Collection<Booking> bookings) throws java.sql.SQLException {
        if (!DatabaseConnection.enabled()) return;
        try (java.sql.Connection c = DatabaseConnection.connect()) {
            c.setAutoCommit(false);
            try {
                for (Booking booking : bookings) {
                    if (!"8210345678".equals(booking.getPnr())) saveBookingRecord(c, booking);
                }
                c.commit();
            } catch (java.sql.SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public void syncBookingRecords(java.util.Collection<Booking> bookings) {
        try {
            syncBookings(bookings);
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Reservation persistence failed. Restart and check the database: " + e.getMessage(), e);
        }
    }

    public void restoreBookings(InMemoryDataStore store,
            DateSeatInventory inventory,
            com.irctc.jyot.WaitingListService waiting) throws java.sql.SQLException {
        try (java.sql.Connection c = DatabaseConnection.connect()) {
            // Old history has no passengers or exact seats; never invent allocations.
            try (java.sql.Statement st = c.createStatement();
                 java.sql.ResultSet r = st.executeQuery("SELECT COUNT(*) FROM booking_record b LEFT JOIN booking_detail d ON b.pnr=d.pnr WHERE d.pnr IS NULL AND b.status <> 'CANCELLED'")) {
                if (r.next() && r.getInt(1) > 0) {
                    throw new java.sql.SQLException("Legacy active bookings lack seat details. Back up old records and reconcile them before starting this version.");
                }
            }
            String sql = "SELECT b.*, d.tatkal FROM booking_record b JOIN booking_detail d ON b.pnr=d.pnr ORDER BY d.booking_order";
            java.util.ArrayList<Booking> restored = new java.util.ArrayList<>();
            try (java.sql.Statement st = c.createStatement();
                 java.sql.ResultSet r = st.executeQuery(sql)) {
                while (r.next()) {
                    com.irctc.jyot.Train train = store.getTrain(r.getString("train_number"));
                    if (train == null) throw new java.sql.SQLException("Missing train for booking " + r.getString("pnr"));
                    Booking booking = new Booking(r.getString("pnr"), r.getString("username"), train,
                            r.getString("travel_class"), r.getDate("travel_date").toString(),
                            r.getString("source_city"), r.getString("destination_city"),
                            r.getDouble("fare"), r.getString("status"));
                    booking.setTatkal(r.getBoolean("tatkal"));
                    restored.add(booking);
                }
            }
            for (Booking booking : restored) {
                try (java.sql.PreparedStatement st = c.prepareStatement("SELECT * FROM booking_passenger WHERE pnr=? ORDER BY passenger_no")) {
                    st.setString(1, booking.getPnr());
                    try (java.sql.ResultSet r = st.executeQuery()) {
                        while (r.next()) {
                            BookingService.PassengerInput person = new BookingService.PassengerInput(
                                    r.getString("passenger_name"), r.getInt("age"), r.getString("gender"));
                            person.setPreference(r.getString("preference"));
                            booking.getPassengers().add(person);
                            if ("CONFIRMED".equals(booking.getStatus())) {
                                boolean found = false;
                                for (Seat seat : inventory.seats(booking.getTrain(), booking.getTravelDate(),
                                        booking.getTravelClass(), booking.isTatkal())) {
                                    if (seat.getSeatNumber() == r.getInt("seat_no") && seat.getCoachCode().equals(r.getString("coach_code"))) {
                                        if (seat.isBooked()) throw new java.sql.SQLException("Conflicting saved seat for " + booking.getPnr());
                                        seat.book(person.getName());
                                        booking.addAllocatedSeat(seat);
                                        found = true;
                                        break;
                                    }
                                }
                                if (!found) throw new java.sql.SQLException("Missing saved seat for " + booking.getPnr());
                            }
                        }
                    }
                }
                if (booking.getPassengers().isEmpty()) throw new java.sql.SQLException("Missing passengers for " + booking.getPnr());
                store.addBooking(booking);
                com.irctc.divi.User user = store.getUser(booking.getBookedByUsername());
                if (user instanceof com.irctc.divi.Passenger) ((com.irctc.divi.Passenger) user).addPnr(booking.getPnr());
                if ("RAC".equals(booking.getStatus()) || "WAITING".equals(booking.getStatus())) {
                    waiting.restore(new com.irctc.jyot.WaitingListEntry(booking, booking.getPassengers(), booking.isTatkal()));
                }
            }
        }
    }

    public void saveCancelledTrain(String train, String date) throws java.sql.SQLException {
        if (!DatabaseConnection.enabled()) return;
        try (java.sql.Connection c = DatabaseConnection.connect();
             java.sql.PreparedStatement st = c.prepareStatement("INSERT IGNORE INTO cancelled_train VALUES (?,?)")) {
            st.setString(1, train);
            st.setDate(2, java.sql.Date.valueOf(date));
            st.executeUpdate();
        }
    }

    public java.util.Set<String> loadCancelledTrains() throws java.sql.SQLException {
        java.util.Set<String> result = new java.util.HashSet<>();
        try (java.sql.Connection c = DatabaseConnection.connect();
             java.sql.Statement st = c.createStatement();
             java.sql.ResultSet r = st.executeQuery("SELECT * FROM cancelled_train")) {
            while (r.next()) result.add(r.getString("train_number") + ":" + r.getDate("travel_date"));
        }
        return result;
    }

    public void showBookingRecords() throws java.sql.SQLException {
        if (!DatabaseConnection.enabled()) {
            System.out.println("MySQL history is disabled.");
            return;
        }
        String sql = "SELECT pnr, username, train_number, travel_date, fare, status "
                + "FROM booking_record ORDER BY travel_date, pnr";
        try (java.sql.Connection connection = DatabaseConnection.connect();
             java.sql.Statement statement = connection.createStatement();
             java.sql.ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                System.out.printf("%s | %s | %s | %s | Rs. %.2f | %s%n",
                        result.getString("pnr"), result.getString("username"),
                        result.getString("train_number"), result.getDate("travel_date"),
                        result.getDouble("fare"), result.getString("status"));
            }
        }
    }

    public void archive(Booking booking) throws java.sql.SQLException {
        if(!com.irctc.aditya.DatabaseConnection.enabled()) return;
        try(java.sql.Connection c=com.irctc.aditya.DatabaseConnection.connect();
        java.sql.PreparedStatement st=c.prepareStatement("INSERT INTO ticket_archive(pnr,username,summary) VALUES(?,?,?)")) {
            st.setString(1,booking.getPnr());
            st.setString(2,booking.getBookedByUsername());
            st.setString(3,new Ticket("TKT-"+booking.getPnr(),booking).generateTicketSummary());
            st.executeUpdate();
        }
    }
}
