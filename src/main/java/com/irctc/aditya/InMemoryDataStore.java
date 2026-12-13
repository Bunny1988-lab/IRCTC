package com.irctc.aditya;

import com.irctc.divi.Admin;
import com.irctc.divi.Passenger;
import com.irctc.divi.User;
import com.irctc.harbin.Booking;
import com.irctc.harbin.Coach;
import com.irctc.harbin.Seat;
import com.irctc.jyot.Route;
import com.irctc.jyot.Station;
import com.irctc.jyot.Train;
import java.util.*;

public class InMemoryDataStore {
    private static InMemoryDataStore instance;
    private final Map<String, User> userMap;
    private final Map<String, Train> trainMap;
    private final Map<String, Station> stationMap;
    private final Map<String, Booking> bookingMap;
    private final Set<String> registeredUsernames;
    public InMemoryDataStore() {
        this.userMap = new HashMap<>();
        this.trainMap = new LinkedHashMap<>();
        this.stationMap = new TreeMap<>();
        this.bookingMap = new LinkedHashMap<>();
        this.registeredUsernames = new HashSet<>();
        initializeSeedData();
        if (DatabaseConnection.enabled()) {
            try {
                loadSavedStations();
                loadSavedTrains();
            } catch (java.sql.SQLException e) {
                throw new IllegalStateException("Cannot load saved stations: " + e.getMessage(), e);
            }
        }
    }

    public static synchronized InMemoryDataStore getInstance() {
        if (instance == null) {
            instance = new InMemoryDataStore();
        }
        return instance;
    }

    public void initializeSeedData() {
        // Stations
        addStation(new Station("Chandigarh Railway Station", "Chandigarh", 5));
        addStation(new Station("New Delhi", "New Delhi", 16));
        addStation(new Station("Jaipur Junction", "Jaipur", 8));
        addStation(new Station("Mumbai Central", "Mumbai", 5));
        addStation(new Station("Pune Junction", "Pune", 6));
        addStation(new Station("Hyderabad Deccan", "Hyderabad", 6));
        addStation(new Station("KSR Bengaluru", "Bengaluru", 10));
        addStation(new Station("Agra Cantt", "Agra", 6));
        addStation(new Station("Bhopal Junction", "Bhopal", 6));
        addStation(new Station("Lucknow Charbagh", "Lucknow", 9));
        addStation(new Station("Varanasi Junction", "Varanasi", 9));
        addStation(new Station("Howrah Junction", "Kolkata", 23));
        addStation(new Station("Patna Junction", "Patna", 7));
        addStation(new Station("Chennai Central", "Chennai", 12));
        // Route 1: Chandigarh to Mumbai
        Route r1 = new Route();
        r1.addStop("Chandigarh", 0.0, "START", "06:00");
        r1.addStop("New Delhi", 250.0, "10:00", "10:15");
        r1.addStop("Jaipur", 550.0, "14:00", "14:15");
        r1.addStop("Mumbai", 1350.0, "23:00", "END");
        // Route 2: Mumbai to Bengaluru
        Route r2 = new Route();
        r2.addStop("Mumbai", 0.0, "START", "07:00");
        r2.addStop("Pune", 150.0, "10:00", "10:15");
        r2.addStop("Hyderabad", 710.0, "18:00", "18:15");
        r2.addStop("Bengaluru", 980.0, "23:00", "END");
        // Route 3: Delhi to Bengaluru
        Route r3 = new Route();
        r3.addStop("New Delhi", 0.0, "START", "06:00");
        r3.addStop("Agra", 230.0, "09:00", "09:15");
        r3.addStop("Bhopal", 700.0, "15:00", "15:15");
        r3.addStop("Bengaluru", 2150.0, "08:00", "END");
        // Route 4: Delhi to Kolkata
        Route r4 = new Route();
        r4.addStop("New Delhi", 0.0, "START", "07:00");
        r4.addStop("Lucknow", 500.0, "13:00", "13:15");
        r4.addStop("Varanasi", 680.0, "17:00", "17:15");
        r4.addStop("Kolkata", 1450.0, "06:00", "END");
        // Route 5: Kolkata to Delhi
        Route r5 = new Route();
        r5.addStop("Kolkata", 0.0, "START", "06:00");
        r5.addStop("Patna", 530.0, "13:00", "13:15");
        r5.addStop("Varanasi", 780.0, "18:00", "18:15");
        r5.addStop("New Delhi", 1450.0, "07:00", "END");
        // Route 6: Bengaluru to Mumbai
        Route r6 = new Route();
        r6.addStop("Bengaluru", 0.0, "START", "06:00");
        r6.addStop("Chennai", 350.0, "11:00", "11:15");
        r6.addStop("Hyderabad", 700.0, "17:00", "17:15");
        r6.addStop("Mumbai", 980.0, "23:00", "END");
        // Train 1: Chandigarh to Mumbai
        Train t1 = new Train(
        "12011", "Chandigarh Mumbai Express", "EXPRESS",
        "Chandigarh", "Mumbai", r1
        );
        t1.addCoach(new Coach("B1", "3A", 6, 4));
        t1.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t1);
        // Train 2: Mumbai to Bengaluru
        Train t2 = new Train(
        "12012", "Mumbai Bengaluru Express", "EXPRESS",
        "Mumbai", "Bengaluru", r2
        );
        t2.addCoach(new Coach("B1", "3A", 6, 4));
        t2.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t2);
        // Train 3: Delhi to Bengaluru
        Train t3 = new Train(
        "12013", "Delhi Bengaluru Express", "EXPRESS",
        "New Delhi", "Bengaluru", r3
        );
        t3.addCoach(new Coach("B1", "3A", 6, 4));
        t3.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t3);
        // Train 4: Delhi to Kolkata
        Train t4 = new Train(
        "12014", "Delhi Kolkata Express", "EXPRESS",
        "New Delhi", "Kolkata", r4
        );
        t4.addCoach(new Coach("B1", "3A", 6, 4));
        t4.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t4);
        // Train 5: Kolkata to Delhi
        Train t5 = new Train(
        "12015", "Kolkata Delhi Express", "EXPRESS",
        "Kolkata", "New Delhi", r5
        );
        t5.addCoach(new Coach("B1", "3A", 6, 4));
        t5.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t5);
        // Train 6: Bengaluru to Mumbai
        Train t6 = new Train(
        "12016", "Bengaluru Mumbai Express", "EXPRESS",
        "Bengaluru", "Mumbai", r6
        );
        t6.addCoach(new Coach("B1", "3A", 6, 4));
        t6.addCoach(new Coach("S1", "SL", 6, 4));
        addTrain(t6);
        // Additional simulated trains for RailRescue connecting journeys & alternatives
        Route r7 = new Route();
        r7.addStop("Chandigarh", 0.0, "START", "06:00");
        r7.addStop("New Delhi", 250.0, "10:00", "END");
        Train t7 = new Train("12017", "Kalka Shatabdi", "SUPERFAST", "Chandigarh", "New Delhi", r7);
        t7.addCoach(new Coach("S1", "SL", 6, 4));
        t7.addCoach(new Coach("B1", "3A", 6, 4));
        t7.addCoach(new Coach("A1", "2A", 5, 4));
        addTrain(t7);

        Route r8 = new Route();
        r8.addStop("New Delhi", 0.0, "START", "16:00");
        r8.addStop("Jaipur", 300.0, "20:00", "20:15");
        r8.addStop("Mumbai", 1350.0, "06:00", "END");
        Train t8 = new Train("12018", "Delhi Mumbai Rajdhani", "RAJDHANI", "New Delhi", "Mumbai", r8);
        t8.addCoach(new Coach("S1", "SL", 6, 4));
        t8.addCoach(new Coach("B1", "3A", 6, 4));
        t8.addCoach(new Coach("A1", "2A", 5, 4));
        t8.addCoach(new Coach("H1", "1A", 4, 4));
        addTrain(t8);

        Route r9 = new Route();
        r9.addStop("New Delhi", 0.0, "START", "18:30");
        r9.addStop("Mumbai", 1350.0, "14:30", "END");
        Train t9 = new Train("12019", "Paschim Express", "EXPRESS", "New Delhi", "Mumbai", r9);
        t9.addCoach(new Coach("S1", "SL", 6, 4));
        t9.addCoach(new Coach("B1", "3A", 6, 4));
        addTrain(t9);

        Route r10 = new Route();
        r10.addStop("New Delhi", 0.0, "START", "13:00");
        r10.addStop("Jaipur", 300.0, "17:30", "END");
        Train t10 = new Train("12020", "Jaipur Superfast", "SUPERFAST", "New Delhi", "Jaipur", r10);
        t10.addCoach(new Coach("S1", "SL", 6, 4));
        t10.addCoach(new Coach("B1", "3A", 6, 4));
        t10.addCoach(new Coach("A1", "2A", 5, 4));
        addTrain(t10);

        Route r11 = new Route();
        r11.addStop("Jaipur", 0.0, "START", "19:00");
        r11.addStop("Mumbai", 800.0, "09:00", "END");
        Train t11 = new Train("12021", "Aravali Express", "EXPRESS", "Jaipur", "Mumbai", r11);
        t11.addCoach(new Coach("S1", "SL", 6, 4));
        t11.addCoach(new Coach("B1", "3A", 6, 4));
        t11.addCoach(new Coach("A1", "2A", 5, 4));
        addTrain(t11);

        Route r12 = new Route();
        r12.addStop("Mumbai", 0.0, "START", "12:00");
        r12.addStop("Pune", 150.0, "15:15", "15:30");
        r12.addStop("Bengaluru", 980.0, "04:00", "END");
        Train t12 = new Train("12022", "Deccan Queen", "SUPERFAST", "Mumbai", "Bengaluru", r12);
        t12.addCoach(new Coach("S1", "SL", 6, 4));
        t12.addCoach(new Coach("B1", "3A", 6, 4));
        t12.addCoach(new Coach("A1", "2A", 5, 4));
        addTrain(t12);

        Route r13 = new Route();
        r13.addStop("New Delhi", 0.0, "START", "14:00");
        r13.addStop("Lucknow", 500.0, "20:00", "20:15");
        r13.addStop("Kolkata", 1450.0, "10:00", "END");
        Train t13 = new Train("12023", "Gomti Superfast", "SUPERFAST", "New Delhi", "Kolkata", r13);
        t13.addCoach(new Coach("S1", "SL", 6, 4));
        t13.addCoach(new Coach("B1", "3A", 6, 4));
        t13.addCoach(new Coach("A1", "2A", 5, 4));
        addTrain(t13);
        // Admin account
        Admin admin = new Admin(
        "ADM001", "admin", "admin123",
        "Chief Commercial Manager",
        "admin@irctc.co.in", "9811002233",
        "NR-OPS-01", "Operations"
        );
        addUser(admin);
        // Passenger accounts
        Passenger p1 = new Passenger(
        "USR101", "rahul", "pass123", "Rahul Sharma",
        "rahul@example.com", "9876543210", 28, "Male"
        );
        addUser(p1);
        Passenger p2 = new Passenger(
        "USR102", "priya", "pass123", "Priya Patel",
        "priya@example.com", "9876501234", 62, "Female"
        );
        addUser(p2);
        if (DatabaseConnection.enabled()) {
            return; // Do not create demo bookings in the database.
        }
        // Sample booking using Train 4
        String samplePnr = "8210345678";
        Booking sampleBooking = new Booking(
        samplePnr, "rahul", t4, "3A", "2026-11-26",
        "New Delhi", "Kolkata", 1450.0, "CONFIRMED"
        );
        Coach b1 = t4.getCoach("B1");
        if (b1 != null) {
            Seat s1 = b1.findNextAvailableSeat();
            if (s1 != null) {
                s1.book("Rahul Sharma");
                sampleBooking.addAllocatedSeat(s1);
            }
        }
        addBooking(sampleBooking);
        p1.addPnr(samplePnr);
    }

    public void addUser(User user) {
        if (user != null) {
            userMap.put(user.getUsername().toLowerCase(), user);
            registeredUsernames.add(user.getUsername().toLowerCase());
        }
    }

    public User getUser(String username) {
        if (username == null) return null;
        return userMap.get(username.trim().toLowerCase());
    }

    public boolean isUsernameTaken(String username) {
        if (username == null) return false;
        return registeredUsernames.contains(username.trim().toLowerCase());
    }

    public int getUserCount() {
        return userMap.size();
    }

    public void addTrain(Train train) {
        if (train != null) {
            trainMap.put(train.getTrainNumber(), train);
        }
    }

    public Train getTrain(String trainNumber) {
        if (trainNumber == null) return null;
        return trainMap.get(trainNumber.trim());
    }

    public Collection<Train> getAllTrains() {
        return trainMap.values();
    }
    // Stations are stored using city names
    public void addStation(Station station) {
        if (station != null) {
            stationMap.put(station.getCity().trim().toLowerCase(), station);
        }
    }

    public void saveNewStation(Station station) throws InputValidator.ValidationException {
        if (DatabaseConnection.enabled()) {
            String sql = "INSERT INTO saved_station(city, station_name, platform_count) VALUES (?, ?, ?)";
            try (java.sql.Connection connection = DatabaseConnection.connect();
                 java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, station.getCity());
                statement.setString(2, station.getStationName());
                statement.setInt(3, station.getPlatformCount());
                statement.executeUpdate();
            } catch (java.sql.SQLException e) {
                throw new InputValidator.ValidationException("Cannot save station: " + e.getMessage());
            }
        }
        addStation(station);
    }

    private void loadSavedStations() throws java.sql.SQLException {
        String sql = "SELECT city, station_name, platform_count FROM saved_station";
        try (java.sql.Connection connection = DatabaseConnection.connect();
             java.sql.Statement statement = connection.createStatement();
             java.sql.ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                String city = result.getString("city");
                String name = result.getString("station_name");
                int platforms = result.getInt("platform_count");
                addStation(new Station(name, city, platforms));
            }
        }
    }

    public Station getStation(String city) {
        if (city == null) return null;
        return stationMap.get(city.trim().toLowerCase());
    }

    public Collection<Station> getAllStations() {
        return stationMap.values();
    }

    public void addBooking(Booking booking) {
        if (booking != null) {
            bookingMap.put(booking.getPnr(), booking);
        }
    }

    public void removeBooking(String pnr) {
        if (pnr != null) {
            bookingMap.remove(pnr.trim());
        }
    }

    public Booking getBooking(String pnr) {
        if (pnr == null) return null;
        return bookingMap.get(pnr.trim());
    }

    public Collection<Booking> getAllBookings() {
        return bookingMap.values();
    }
    public Collection<User> getAllUsers() {
        return new ArrayList<>(userMap.values());
    }

    public void saveNewTrain(Train train) throws InputValidator.ValidationException {
        if (DatabaseConnection.enabled()) {
            String sql = "INSERT INTO saved_train VALUES (?, ?, ?, ?, ?)";
            try (java.sql.Connection c = DatabaseConnection.connect();
                 java.sql.PreparedStatement st = c.prepareStatement(sql)) {
                st.setString(1, train.getTrainNumber());
                st.setString(2, train.getTrainName());
                st.setString(3, train.getTrainType());
                st.setString(4, train.getSourceCity());
                st.setString(5, train.getDestinationCity());
                st.executeUpdate();
            } catch (java.sql.SQLException e) {
                throw new InputValidator.ValidationException("Cannot save train: " + e.getMessage());
            }
        }
        addTrain(train);
    }

    private void loadSavedTrains() throws java.sql.SQLException {
        try (java.sql.Connection c = DatabaseConnection.connect();
             java.sql.Statement st = c.createStatement();
             java.sql.ResultSet r = st.executeQuery("SELECT * FROM saved_train")) {
            while (r.next()) {
                String from = r.getString("source_city");
                String to = r.getString("destination_city");
                Route route = new Route();
                route.addStop(from, 0.0, "START", "08:00");
                route.addStop(to, 500.0, "16:00", "END");
                Train train = new Train(r.getString("train_number"), r.getString("train_name"),
                        r.getString("train_type"), from, to, route);
                train.addCoach(new Coach("S1", "SL", 6, 4));
                train.addCoach(new Coach("B1", "3A", 6, 4));
                addTrain(train);
            }
        }
    }
}
