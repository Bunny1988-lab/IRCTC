package com.irctc.divi;

import com.irctc.aditya.Payment;
import com.irctc.divi.FoodItem;
import com.irctc.jyot.ComplaintService;
import com.irctc.jyot.Complaint;
import com.irctc.aditya.ConsoleUtil;
import com.irctc.aditya.InMemoryDataStore;
import com.irctc.aditya.InputValidator;
import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService;
import com.irctc.harbin.Coach;
import com.irctc.harbin.Ticket;
import com.irctc.jyot.Route;
import com.irctc.jyot.Station;
import com.irctc.jyot.Train;
import com.irctc.jyot.TrainService;
import com.irctc.harbin.RoutePlanner;
import com.irctc.jyot.TatkalBookingService;
import com.irctc.divi.TrainStatusService;
import com.irctc.aditya.TicketFile;
import com.irctc.aditya.FareCalculator;
import com.irctc.aditya.RecoveryFareCalculator;
import com.irctc.aditya.RecoveryPaymentService;
import com.irctc.harbin.ConnectingJourney;
import com.irctc.harbin.ReplacementBookingService;
import com.irctc.jyot.AlternativeJourneyService;
import com.irctc.jyot.RecoveryPlan;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class Main {
    private static final String APP_NAME = "IRCTC RAILWAY RESERVATION";
    private static final String APP_VERSION = "3.0.0-DEMO";
    private final InMemoryDataStore dataStore;
    private final AuthService authService;
    private final TrainService trainService;
    private final BookingService bookingService;
    private final TrainStatusService statusService=new TrainStatusService();
    private final ComplaintService complaints=new ComplaintService();
    private final RoutePlanner routePlanner=new RoutePlanner();
    private final RecoveryPaymentService recoveryPaymentService;
    private final ReplacementBookingService replacementBookingService;
    private final AlternativeJourneyService alternativeJourneyService;

    public Main() {
        this.dataStore = InMemoryDataStore.getInstance();
        this.authService = new AuthService(dataStore);
        this.trainService = new TrainService(dataStore);
        this.bookingService = new BookingService(dataStore);
        this.recoveryPaymentService = new RecoveryPaymentService(bookingService.payments);
        this.replacementBookingService = new ReplacementBookingService(bookingService, statusService, recoveryPaymentService);
        this.alternativeJourneyService = new AlternativeJourneyService(trainService, bookingService, statusService);
    }

    public static void main(String[] args) {
        boolean nonInteractive = args != null && args.length > 0 && "--non-interactive".equalsIgnoreCase(args[0]);
        boolean demoMode = args != null && args.length > 0 && "--demo".equalsIgnoreCase(args[0]);

        if (!nonInteractive && !demoMode) {
            if (!com.irctc.aditya.DatabaseConnection.enabled()) {
                ConsoleUtil.printError("MySQL database connection is not configured (IRCTC_DB_USER is not set).");
                System.out.println("Startup stopped to prevent temporary in-memory data loss.");
                com.irctc.aditya.DatabaseConnection.printConfigInstructions();
                return;
            }
            try {
                com.irctc.aditya.DatabaseConnection.checkConnection();
            } catch (java.sql.SQLException e) {
                ConsoleUtil.printError("Database connection failed: " + e.getMessage());
                com.irctc.aditya.DatabaseConnection.printConfigInstructions();
                return;
            }
        } else if (demoMode) {
            ConsoleUtil.printInfo("Running in temporary IN-MEMORY DEMO mode. Registered users and bookings will NOT persist after exit.");
        }

        Main app;
        try {
            app = new Main();
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
            return;
        }
        if (nonInteractive) {
            System.out.println("========================================");
            System.out.println("       " + APP_NAME);
            System.out.println("                 Version " + APP_VERSION);
            System.out.println("========================================");
            System.out.println("[INFO] Verified: In-Memory DataStore initialized with "
            + app.trainService.getAllTrains().size() + " trains and "
            + app.trainService.getAllStations().size() + " stations.");
            return;
        }
        try {
            app.runMainMenu();
        } catch (IllegalStateException e) {
            ConsoleUtil.printError(e.getMessage());
            System.out.println("Application stopped. Check MySQL before restarting.");
        }
    }

    public void runMainMenu() {
        boolean running = true;
        while (running) {
            ConsoleUtil.printHeader(APP_NAME);
            System.out.println("1. Register Passenger");
            System.out.println("2. Login");
            System.out.println("3. Search Trains");
            System.out.println("4. View Stations");
            System.out.println("5. Check PNR Status");
            System.out.println("6. Exit");
            ConsoleUtil.printDivider();
            int choice = ConsoleUtil.readInt("Enter your choice", 1, 6);
            if (choice == 1) {
                handleRegistration();
            } else if (choice == 2) {
                handleLogin();
            } else if (choice == 3) {
                handleTrainSearch();
            } else if (choice == 4) {
                handleViewStations();
            } else if (choice == 5) {
                handleCheckPnrStatus();
            } else if (choice == 6) {
                running = false;
                ConsoleUtil.printInfo("Thank you for using IRCTC Railway Reservation. Goodbye!");
            }
        }
    }

    public void runPassengerMenu(Passenger passenger) {
        boolean loggedIn = true;
        while (loggedIn) {
            ConsoleUtil.printHeader("PASSENGER MENU (" + passenger.getUsername() + ")");
            System.out.println("1. Search Trains");
            System.out.println("2. View All Trains");
            System.out.println("3. Book Ticket");
            System.out.println("4. Tatkal Booking");
            System.out.println("5. View My Bookings");
            System.out.println("6. Cancel Ticket");
            System.out.println("7. Check PNR Status");
            System.out.println("8. Date-wise Seat Availability");
            System.out.println("9. Train Running Status");
            System.out.println("10. Food Order / History");
            System.out.println("11. Payment History / Fare Comparison");
            System.out.println("12. Complaint / Feedback");
            System.out.println("13. RailRescue (Connecting Journey & Recovery)");
            System.out.println("14. Logout");
            ConsoleUtil.printDivider();
            int choice = ConsoleUtil.readInt("Enter your choice", 1, 14);
            if (choice == 1) {
                handleTrainSearch();
            } else if (choice == 2) {
                handleViewAllTrains();
            } else if (choice == 3) {
                handleBookTicket(passenger);
            } else if (choice == 4) {
                handleBookTicket(passenger, true);
            } else if (choice == 5) {
                handleViewMyBookings(passenger);
            } else if (choice == 6) {
                handleCancelTicket(passenger);
            } else if (choice == 7) {
                handleCheckPnrStatus();
            } else if (choice == 8) {
                handleAvailability();
            } else if (choice == 9) {
                String trainNo = ConsoleUtil.readString("Train number");
                Train train = trainService.getTrainByNumber(trainNo);
                String date = ConsoleUtil.readString("Journey date (YYYY-MM-DD, or Enter for today)");
                if (date.isEmpty()) {
                    date = LocalDate.now().toString();
                }
                boolean cancelled = train != null && bookingService.isTrainCancelled(train.getTrainNumber(), date);
                statusService.show(train, date, cancelled);
                ConsoleUtil.pressEnterToContinue();
            } else if (choice == 10) {
                handleFood(passenger);
            } else if (choice == 11) {
                handlePayments(passenger);
            } else if (choice == 12) {
                handleComplaint(passenger);
            } else if (choice == 13) {
                runRailRescueMenu(passenger);
            } else if (choice == 14) {
                loggedIn = false;
                ConsoleUtil.printSuccess("Logged out successfully.");
            }
        }
    }

    public void runAdminMenu(Admin admin) {
        boolean loggedIn = true;
        while (loggedIn) {
            ConsoleUtil.printHeader("ADMIN MENU (" + admin.getUsername() + ")");
            System.out.println("1. Add Train");
            System.out.println("2. View All Trains");
            System.out.println("3. Add Station");
            System.out.println("4. View All Stations");
            System.out.println("5. View Bookings");
            System.out.println("6. Revenue Report / CSV");
            System.out.println("7. Cancel Train on Date / Refund");
            System.out.println("8. Update Running Status");
            System.out.println("9. Manage Food Menu / CSV");
            System.out.println("10. Manage Complaints");
            System.out.println("11. View Saved MySQL Booking Records");
            System.out.println("12. RailRescue Disrupted & Recovered Journeys");
            System.out.println("13. Logout");
            ConsoleUtil.printDivider();
            int choice = ConsoleUtil.readInt("Enter your choice", 1, 13);
            if (choice == 1) {
                handleAddTrain();
            } else if (choice == 2) {
                handleViewAllTrains();
            } else if (choice == 3) {
                handleAddStation();
            } else if (choice == 4) {
                handleViewStations();
            } else if (choice == 5) {
                handleViewAllBookings();
            } else if (choice == 6) {
                bookingService.payments.report();
                recoveryPaymentService.printAdminSummary();
                try {
                    bookingService.payments.export();
                    System.out.println("Saved revenue.csv");
                    bookingService.payments.archive();
                } catch(java.io.IOException | java.sql.SQLException e) {
                    System.out.println(e.getMessage());
                }
            } else if (choice == 7) {
                handleTrainCancellation();
            } else if (choice == 8) {
                handleStatusUpdate();
            } else if (choice == 9) {
                handleMenu();
            } else if (choice == 10) {
                handleResolveComplaint();
            } else if (choice == 11) {
                try {
                    new TicketFile().showBookingRecords();
                } catch (java.sql.SQLException e) {
                    System.out.println(e.getMessage());
                }
            } else if (choice == 12) {
                handleAdminRailRescueReport();
            } else if (choice == 13) {
                loggedIn = false;
                ConsoleUtil.printSuccess("Admin logged out successfully.");
            }
        }
    }

    public void handleRegistration() {
        ConsoleUtil.printSubHeader("Passenger Registration");
        String username = ConsoleUtil.readString("Enter Username");
        String password = ConsoleUtil.readString("Enter Password");
        String fullName = ConsoleUtil.readString("Enter Full Name");
        String email = ConsoleUtil.readString("Enter Email");
        String phone = ConsoleUtil.readString("Enter 10-Digit Mobile");
        int age = ConsoleUtil.readInt("Enter Age", 1, 120);
        String gender;
        while (true) {
            try {
                gender = InputValidator.validateGender(ConsoleUtil.readString("Enter Gender (Male/Female/Other)"));
                break;
            } catch (InputValidator.ValidationException e) {
                ConsoleUtil.printError(e.getMessage());
            }
        }
        try {
            Passenger p = authService.registerPassenger(username, password, fullName, email, phone, age, gender);
            ConsoleUtil.printSuccess("Registration successful! Welcome, " + p.getFullName() + ". Please login to proceed.");
        } catch (InputValidator.ValidationException e) {
            ConsoleUtil.printError("Registration Failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleLogin() {
        ConsoleUtil.printSubHeader("User Login");
        String username = ConsoleUtil.readString("Enter Username");
        String password = ConsoleUtil.readString("Enter Password");
        try {
            User user = authService.login(username, password);
            ConsoleUtil.printSuccess("Welcome back, " + user.getFullName() + " [" + user.getRole() + "]!");
            user.displayProfile();
            if (user instanceof Admin) {
                runAdminMenu((Admin) user);
            } else if (user instanceof Passenger) {
                JourneyMonitor.showLoginAlerts(user.getUsername(),
                        replacementBookingService.getJourneysForUser(user.getUsername()),
                        bookingService, statusService);
                runPassengerMenu((Passenger) user);
            }
        } catch (InputValidator.ValidationException e) {
            ConsoleUtil.printError("Login Failed: " + e.getMessage());
            ConsoleUtil.pressEnterToContinue();
        }
    }

    public void handleTrainSearch() {
        ConsoleUtil.printSubHeader("Search Trains by Route");
        String src = ConsoleUtil.readString("Enter Source City (e.g., New Delhi, Mumbai)");
        String dest = ConsoleUtil.readString("Enter Destination City (e.g., Varanasi, Kolkata)");
        List<Train> results = trainService.searchTrains(src, dest);
        if (results.isEmpty()) {
            ConsoleUtil.printInfo("No trains found between " + src + " and " + dest + ".");
        } else {
            System.out.println("\nMatching Trains (" + results.size() + " found):");
            System.out.printf("%-6s | %-24s | %-12s | %-20s -> %-20s%n",
            "Train#", "Train Name", "Type", "Source City", "Destination City");
            ConsoleUtil.printDivider();
            for (Train t : results) {
                System.out.printf("%-6s | %-24s | %-12s | %-20s -> %-20s%n",
                t.getTrainNumber(), t.getTrainName(), t.getTrainType(),
                t.getSourceCity(), t.getDestinationCity());
            }
            String viewDetails = ConsoleUtil.readString(
            "\nEnter Train Number to inspect route/seats (or press Enter to skip)"
            );
            if (!viewDetails.isEmpty()) {
                trainService.displayTrainDetails(viewDetails);
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleViewStations() {
        ConsoleUtil.printSubHeader("Railway Stations Directory");
        List<Station> stations = trainService.getAllStations();
        System.out.printf("%-25s | %-18s | %s%n",
        "Station Name", "City", "Platforms");
        ConsoleUtil.printDivider();
        for (Station s : stations) {
            System.out.println(s);
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleCheckPnrStatus() {
        ConsoleUtil.printSubHeader("PNR Status Enquiry");
        String pnr = ConsoleUtil.readString("Enter 10-Digit PNR Number");
        Booking booking = bookingService.getPnrStatus(pnr);
        if (booking == null) {
            ConsoleUtil.printError("No booking record found for PNR: " + pnr);
        } else {
            Ticket ticket = new Ticket("TKT-" + pnr.substring(0, Math.min(6, pnr.length())), booking);
            ticket.printTicket();
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleBookTicket(Passenger passenger) {
        handleBookTicket(passenger,false);
    }

    public void handleBookTicket(Passenger passenger,boolean tatkal) {
        ConsoleUtil.printSubHeader("Book Railway Ticket");
        String trainNumber = ConsoleUtil.readString("Enter Train Number (e.g., 12011, 12012):");
        Train train = trainService.getTrainByNumber(trainNumber);
        if (train == null) {
            ConsoleUtil.printError("Train " + trainNumber + " does not exist.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        trainService.displayTrainDetails(trainNumber);
        String fromCity = ConsoleUtil.readString("Enter Boarding City");
        String toCity = ConsoleUtil.readString("Enter Destination City");
        String travelClass = ConsoleUtil.readString("Enter Travel Class (SL / 3A / 2A / 1A)").toUpperCase();
        String travelDate = ConsoleUtil.readString("Enter Travel Date (YYYY-MM-DD)");
        int count = ConsoleUtil.readInt("Enter Number of Passengers (1-6)", 1, 6);
        List<BookingService.PassengerInput> passengerList = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            System.out.println("\n--- Passenger " + i + " Details ---");
            String pName;
            while (true) {
                try {
                    pName = InputValidator.validatePassengerName(ConsoleUtil.readString("Full Name"));
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            int pAge = ConsoleUtil.readInt("Age", 1, 120);
            String pGender;
            while (true) {
                try {
                    pGender = InputValidator.validateGender(ConsoleUtil.readString("Gender (Male/Female/Other)"));
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            String pPreference;
            while (true) {
                try {
                    pPreference = InputValidator.validateBerthPreference(
                        ConsoleUtil.readString("Berth preference (Lower/Middle/Upper/Side Lower/Side Upper/No Preference)")
                    );
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            BookingService.PassengerInput input = new BookingService.PassengerInput(pName, pAge, pGender);
            input.setPreference(pPreference);
            passengerList.add(input);
        }
        try {
            String method = readPaymentMethod();
            Ticket ticket;
            if(tatkal) ticket=new TatkalBookingService(bookingService).book(passenger.getUsername(),trainNumber,travelClass,travelDate,fromCity,toCity,passengerList,method);
            else ticket=bookingService.bookTicket(passenger.getUsername(),trainNumber,travelClass,travelDate,fromCity,toCity,passengerList,false,method);
            ConsoleUtil.printSuccess("Booking recorded successfully!");
            ticket.printTicket();
        } catch (BookingService.BookingException e) {
            ConsoleUtil.printError("Booking Failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleViewMyBookings(Passenger passenger) {
        ConsoleUtil.printSubHeader("My Booking History");
        List<Booking> bookings = bookingService.getBookingsByUser(passenger.getUsername());
        if (bookings.isEmpty()) {
            ConsoleUtil.printInfo("You have not booked any tickets yet.");
        } else {
            for (Booking b : bookings) {
                System.out.println(b);
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleCancelTicket(Passenger passenger) {
        ConsoleUtil.printSubHeader("Ticket Cancellation");
        String pnr = ConsoleUtil.readString("Enter 10-Digit PNR to cancel");
        try {
            Booking booking=bookingService.getPnrStatus(pnr);
            if(booking==null || !booking.getBookedByUsername().equals(passenger.getUsername())) throw new BookingService.BookingException("Invalid PNR for this account");
            boolean cancelled = bookingService.cancelTicket(pnr);
            if (cancelled) {
                ConsoleUtil.printSuccess("Ticket for PNR " + pnr + " has been cancelled. Seats released to inventory.");
            }
        } catch (BookingService.BookingException e) {
            ConsoleUtil.printError("Cancellation Failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleFood(Passenger passenger) {
        String pnr=ConsoleUtil.readString("PNR");
        Booking b=bookingService.getPnrStatus(pnr);
        if(b==null || !b.getBookedByUsername().equals(passenger.getUsername()) ) {
            ConsoleUtil.printError("Valid PNR required");
            return;
        }
        int choice = ConsoleUtil.readInt("1. Order meal  2. Order history", 1, 2);
        if (choice == 1) {
            if (!b.getStatus().equals("CONFIRMED")) {
                System.out.println("Confirmed PNR required to order.");
                return;
            }
            bookingService.food.menu.show();
            FoodItem item = bookingService.food.menu.get(ConsoleUtil.readInt("Meal", 1, bookingService.food.menu.size()));
            try {
                bookingService.food.order(pnr, item, readPaymentMethod());
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        } else {
            bookingService.food.history(pnr);
        }
    }

    private String readPaymentMethod() {
        while (true) {
            String method = ConsoleUtil.readString("Payment method (UPI/CARD)").trim().toUpperCase();
            if ("UPI".equals(method) || "CARD".equals(method)) {
                return method;
            }
            ConsoleUtil.printError("Invalid payment method. Please enter UPI or CARD.");
        }
    }

    public void handleAddTrain() {
        ConsoleUtil.printSubHeader("Admin: Register New Train");
        String trainNumber = ConsoleUtil.readString("Enter 5-Digit Train Number");
        String trainName = ConsoleUtil.readString("Enter Train Name");
        String trainType = ConsoleUtil.readString("Enter Train Type (EXPRESS / SUPERFAST / RAJDHANI)");
        String src = ConsoleUtil.readString("Enter Source City");
        String dest = ConsoleUtil.readString("Enter Destination City");
        Route route = new Route();
        route.addStop(src, 0.0, "START", "08:00");
        route.addStop(dest, 500.0, "16:00", "END");
        Train newTrain = new Train(trainNumber, trainName, trainType, src, dest, route);
        newTrain.addCoach(new Coach("S1", "SL", 6, 4));
        newTrain.addCoach(new Coach("B1", "3A", 6, 4));
        try {
            trainService.addTrain(newTrain);
            ConsoleUtil.printSuccess("Train " + trainNumber + " (" + trainName + ") added successfully with 48 seats.");
        } catch (InputValidator.ValidationException e) {
            ConsoleUtil.printError("Failed to add train: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleViewAllTrains() {
        ConsoleUtil.printSubHeader("All Registered Trains");
        List<Train> trains = trainService.getAllTrains();
        if (trains.isEmpty()) {
            ConsoleUtil.printInfo("No trains available.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String journeyDate = null;
        while (true) {
            String input = ConsoleUtil.readString("Enter Journey Date (YYYY-MM-DD) for seat availability & status (or press Enter to skip)");
            if (input.isEmpty()) {
                break;
            }
            try {
                InputValidator.validateTravelDate(input);
                journeyDate = input.trim();
                break;
            } catch (InputValidator.ValidationException e) {
                ConsoleUtil.printError(e.getMessage());
            }
        }

        for (Train t : trains) {
            System.out.println("\n================================================================================");
            System.out.println("Train Number : " + t.getTrainNumber() + " | Name: " + t.getTrainName() + " | Type: " + t.getTrainType());
            System.out.println("Source       : " + t.getSourceCity() + " -> Destination: " + t.getDestinationCity());

            Route route = t.getRoute();
            double totalDistance = 0.0;
            if (route != null && !route.getCities().isEmpty()) {
                List<String> cities = route.getCities();
                List<Double> dists = route.getCumulativeDistancesKm();
                List<String> arrs = route.getArrivalTimes();
                List<String> deps = route.getDepartureTimes();
                totalDistance = dists.get(dists.size() - 1);

                StringBuilder routeStr = new StringBuilder();
                for (int i = 0; i < cities.size(); i++) {
                    if (i > 0) routeStr.append(" -> ");
                    routeStr.append(cities.get(i));
                }
                System.out.println("Complete Route: " + routeStr);
                if (cities.size() > 2) {
                    StringBuilder inter = new StringBuilder();
                    for (int i = 1; i < cities.size() - 1; i++) {
                        if (inter.length() > 0) inter.append(", ");
                        inter.append(cities.get(i));
                    }
                    System.out.println("Intermediate Stations: " + inter);
                } else {
                    System.out.println("Intermediate Stations: None (Direct)");
                }
                System.out.println("Total Journey Distance: " + totalDistance + " km");
                System.out.println("\n  Stop | Station              | Leg Dist | Cumul Dist | Arrival | Departure");
                System.out.println("  ---------------------------------------------------------------------------");
                for (int i = 0; i < cities.size(); i++) {
                    double legDist = (i == 0) ? 0.0 : (dists.get(i) - dists.get(i - 1));
                    System.out.printf("  %-4d | %-20s | %6.1f km | %8.1f km | %-7s | %-7s%n",
                            (i + 1), cities.get(i), legDist, dists.get(i), arrs.get(i), deps.get(i));
                }
            }

            Set<String> classes = new LinkedHashSet<>();
            StringBuilder coachList = new StringBuilder();
            for (Coach c : t.getCoaches()) {
                classes.add(c.getTravelClass());
                if (coachList.length() > 0) coachList.append(", ");
                coachList.append(c.getCoachCode()).append(" [").append(c.getTravelClass()).append(", ").append(c.getTotalSeatCount()).append(" seats]");
            }
            System.out.println("\nCoaches       : " + coachList);
            System.out.println("Classes       : " + String.join(", ", classes));
            System.out.println("Total Capacity: " + t.getTotalSeats() + " seats");

            System.out.println("\n  Class | Normal Quota | Tatkal Quota | Adult Fare (Full) | Tatkal Fare");
            System.out.println("  ------------------------------------------------------------------------");
            for (String cls : classes) {
                int normalQuota = bookingService.quotaSeats(t, cls, false);
                int tatkalQuota = bookingService.quotaSeats(t, cls, true);
                double baseFare = FareCalculator.calculateFare(cls, totalDistance, 30);
                double tatkalFare = baseFare + 100.0;
                if (journeyDate != null) {
                    int availNormal = bookingService.available(t, journeyDate, cls, false);
                    int availTatkal = bookingService.available(t, journeyDate, cls, true);
                    System.out.printf("  %-5s | %4d (Avail: %2d) | %4d (Avail: %2d) | Rs. %8.0f     | Rs. %8.0f%n",
                            cls, normalQuota, availNormal, tatkalQuota, availTatkal, baseFare, tatkalFare);
                } else {
                    System.out.printf("  %-5s | %-12d | %-12d | Rs. %8.0f     | Rs. %8.0f%n",
                            cls, normalQuota, tatkalQuota, baseFare, tatkalFare);
                }
            }

            if (journeyDate != null) {
                boolean cancelled = bookingService.isTrainCancelled(t.getTrainNumber(), journeyDate);
                System.out.println("\nDate (" + journeyDate + ") Status: " + (cancelled ? "CANCELLED" : "ACTIVE"));
                statusService.show(t, cancelled);
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleAddStation() {
        ConsoleUtil.printSubHeader("Admin: Register New Station");
        String name = ConsoleUtil.readString("Enter Station Name");
        String city = ConsoleUtil.readString("Enter City Name");
        int platforms = ConsoleUtil.readInt("Enter Number of Platforms", 1, 50);
        Station station = new Station(name, city, platforms);
        try {
            trainService.addStation(station);
            ConsoleUtil.printSuccess("Station " + name + " in " + city + " added successfully.");
        } catch (InputValidator.ValidationException e) {
            ConsoleUtil.printError("Failed to add station: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleViewAllBookings() {
        ConsoleUtil.printSubHeader("Admin: System-Wide Reservations");
        List<Booking> allBookings = bookingService.getAllBookings();
        if (allBookings.isEmpty()) {
            ConsoleUtil.printInfo("No bookings currently in system.");
        } else {
            System.out.println("Total Reservations: " + allBookings.size());
            ConsoleUtil.printDivider();
            for (Booking b : allBookings) {
                System.out.println(b);
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private Booking ownBooking(Passenger passenger) {
        Booking b=bookingService.getPnrStatus(ConsoleUtil.readString("PNR"));
        if(b==null || !b.getBookedByUsername().equalsIgnoreCase(passenger.getUsername())) {
            System.out.println("PNR not found in your bookings.");
            return null;
        }
        return b;
    }

    public void handleAvailability() {
        Train train=trainService.getTrainByNumber(ConsoleUtil.readString("Train number"));
        if(train==null) {
            System.out.println("Train not found");
            return;
        }
        String date=ConsoleUtil.readString("Travel date YYYY-MM-DD");
        String type=ConsoleUtil.readString("Class SL/3A/2A/1A");
        try {
            InputValidator.validateTravelDate(date);
        }
        catch(InputValidator.ValidationException e) {
            System.out.println(e.getMessage());
            return;
        }
        System.out.println("Normal: "+bookingService.available(train,date,type,false));
        System.out.println("Tatkal: "+bookingService.available(train,date,type,true));
    }

    public void handlePayments(Passenger passenger) {
        int choice=ConsoleUtil.readInt("1. Payment history 2. Compare fares",1,2);
        if(choice==1) {
            Booking b=ownBooking(passenger);
            if(b!=null) bookingService.payments.history(b.getPnr());
        }
        else {
            String from=ConsoleUtil.readString("From"), to=ConsoleUtil.readString("To");
            routePlanner.compare(trainService.searchTrains(from,to),from,to,ConsoleUtil.readString("Class").toUpperCase(),ConsoleUtil.readInt("Age",1,120));
        }
    }

    public void handleComplaint(Passenger passenger) {
        int choice=ConsoleUtil.readInt("1. Submit feedback 2. History",1,2);
        if(choice==2) {
            complaints.show(passenger.getUsername());
            return;
        }
        Booking b=ownBooking(passenger);
        if(b!=null) try {
            complaints.add(passenger.getUsername(),b.getPnr(),ConsoleUtil.readString("Message"),ConsoleUtil.readInt("Rating 1-5",1,5));
        }
        catch(IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    public void handleTrainCancellation() {
        String train=ConsoleUtil.readString("Train number"),date=ConsoleUtil.readString("Travel date");
        try {
            InputValidator.validateTravelDate(date);
            bookingService.cancelTrain(train,date);
            System.out.println("Train cancelled for date.");
        }
        catch(InputValidator.ValidationException | BookingService.BookingException e) {
            System.out.println(e.getMessage());
        }
    }

    public void handleStatusUpdate() {
        Train train = trainService.getTrainByNumber(ConsoleUtil.readString("Train number"));
        if (train == null) {
            ConsoleUtil.printError("Train not found.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String travelDate = ConsoleUtil.readString("Journey Date (YYYY-MM-DD, or Enter for today)");
        if (travelDate.isEmpty()) {
            travelDate = LocalDate.now().toString();
        }
        if (train.getRoute() != null) {
            System.out.println("Route stops: " + String.join(" -> ", train.getRoute().getCities()));
        }
        try {
            statusService.update(train, travelDate, ConsoleUtil.readString("Current stop"), ConsoleUtil.readInt("Delay minutes", 0, 1440));
            ConsoleUtil.printSuccess("Date-wise train running status updated for " + travelDate + ".");
        } catch (IllegalArgumentException e) {
            ConsoleUtil.printError(e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleMenu() {
        bookingService.food.menu.show();
        int choice=ConsoleUtil.readInt("1. Add 2. Export CSV 3. Import CSV",1,3);
        try {
            if(choice==1) bookingService.food.menu.add(ConsoleUtil.readString("Meal name"),ConsoleUtil.readInt("Price",1,1000));
            else if(choice==2) bookingService.food.menu.export();
            else bookingService.food.menu.importFile();
        } catch(java.io.IOException | IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    public void handleResolveComplaint() {
        complaints.show(null);
        try {
            int choice = ConsoleUtil.readInt("1. Resolve  2. Delete resolved complaint  3. Back", 1, 3);
            if (choice == 3) {
                return;
            }
            int id = ConsoleUtil.readInt("Complaint ID", 1, 100000);
            if (choice == 1) {
                complaints.resolve(id, ConsoleUtil.readString("Response"));
                System.out.println("Complaint resolved.");
            } else {
                complaints.deleteResolved(id);
                System.out.println("Resolved complaint deleted.");
            }
        }
        catch(IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    public void runRailRescueMenu(Passenger passenger) {
        boolean inMenu = true;
        while (inMenu) {
            ConsoleUtil.printHeader("RAILRESCUE");
            System.out.println("1. Book Connecting Journey");
            System.out.println("2. Link Existing PNRs");
            System.out.println("3. View My Connecting Journeys");
            System.out.println("4. Check Journey Risk");
            System.out.println("5. Find and Recover Disrupted Journey");
            System.out.println("6. View Recovery History");
            System.out.println("7. Back");
            ConsoleUtil.printDivider();
            int choice = ConsoleUtil.readInt("Enter your choice", 1, 7);
            if (choice == 1) {
                handleBookConnectingJourney(passenger);
            } else if (choice == 2) {
                handleLinkExistingPnrs(passenger);
            } else if (choice == 3) {
                handleViewConnectingJourneys(passenger);
            } else if (choice == 4) {
                handleCheckJourneyRisk(passenger);
            } else if (choice == 5) {
                handleFindAndRecover(passenger);
            } else if (choice == 6) {
                handleViewRecoveryHistory(passenger);
            } else if (choice == 7) {
                inMenu = false;
            }
        }
    }

    private void handleBookConnectingJourney(Passenger passenger) {
        ConsoleUtil.printSubHeader("Book Connecting Journey (2 Trains)");
        String fromCity = ConsoleUtil.readString("Enter Starting Station");
        String toCity = ConsoleUtil.readString("Enter Final Destination");
        String travelDate = ConsoleUtil.readString("Enter Journey Date (YYYY-MM-DD)");
        try {
            InputValidator.validateTravelDate(travelDate);
        } catch (InputValidator.ValidationException e) {
            ConsoleUtil.printError(e.getMessage());
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String travelClass = ConsoleUtil.readString("Enter Preferred Class (SL / 3A / 2A / 1A)").toUpperCase();
        int count = ConsoleUtil.readInt("Enter Number of Passengers (1-6)", 1, 6);
        List<BookingService.PassengerInput> passengerList = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            System.out.println("\n--- Passenger " + i + " Details ---");
            String pName;
            while (true) {
                try {
                    pName = InputValidator.validatePassengerName(ConsoleUtil.readString("Full Name"));
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            int pAge = ConsoleUtil.readInt("Age", 1, 120);
            String pGender;
            while (true) {
                try {
                    pGender = InputValidator.validateGender(ConsoleUtil.readString("Gender (Male/Female/Other)"));
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            String pPref;
            while (true) {
                try {
                    pPref = InputValidator.validateBerthPreference(
                            ConsoleUtil.readString("Berth preference (Lower/Middle/Upper/Side Lower/Side Upper/No Preference)"));
                    break;
                } catch (InputValidator.ValidationException e) {
                    ConsoleUtil.printError(e.getMessage());
                }
            }
            BookingService.PassengerInput input = new BookingService.PassengerInput(pName, pAge, pGender);
            input.setPreference(pPref);
            passengerList.add(input);
        }

        List<AlternativeJourneyService.ConnectingOption> options = alternativeJourneyService
                .searchConnectingOptions(fromCity, toCity, travelDate, travelClass, passengerList);
        if (options.isEmpty()) {
            ConsoleUtil.printInfo("No suitable two-train connecting journeys found with confirmed seats.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        for (int i = 0; i < options.size(); i++) {
            AlternativeJourneyService.ConnectingOption o = options.get(i);
            System.out.println("\n[" + (i + 1) + "] " + o.firstTrain.getTrainNumber() + " (" + o.firstTrain.getTrainName()
                    + ") -> " + o.viaCity + " -> " + o.secondTrain.getTrainNumber() + " (" + o.secondTrain.getTrainName() + ")");
            System.out.println("    Leg 1: Dep " + o.dep1.toLocalDate() + " " + o.dep1.toLocalTime()
                    + " | Arr " + o.arr1.toLocalDate() + " " + o.arr1.toLocalTime() + " | Avail: " + o.avail1 + " | Fare: Rs. " + o.fare1);
            System.out.println("    Leg 2: Dep " + o.dep2.toLocalDate() + " " + o.dep2.toLocalTime()
                    + " | Arr " + o.arr2.toLocalDate() + " " + o.arr2.toLocalTime() + " | Avail: " + o.avail2 + " | Fare: Rs. " + o.fare2);
            System.out.printf("    Transfer Wait: %d min | Total Duration: %d min | Total Fare: Rs. %.2f%n",
                    o.transferMinutes, o.totalDurationMinutes, o.totalFare);
        }
        int sel = ConsoleUtil.readInt("Select option (0 to cancel)", 0, options.size());
        if (sel == 0) {
            return;
        }
        String method = readPaymentMethod();
        try {
            ConnectingJourney cj = replacementBookingService.bookConnectingJourney(
                    passenger.getUsername(), options.get(sel - 1), travelClass, passengerList, method);
            ConsoleUtil.printSuccess("Connecting Journey booked! Journey ID: " + cj.getJourneyId());
            System.out.println("First Leg PNR  : " + cj.getFirstPnr());
            System.out.println("Second Leg PNR : " + cj.getSecondPnr());
            System.out.println("Journey Status : " + cj.getJourneyStatus());
        } catch (BookingService.BookingException e) {
            ConsoleUtil.printError("Connecting booking failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private void handleLinkExistingPnrs(Passenger passenger) {
        ConsoleUtil.printSubHeader("Link Two Existing PNRs");
        String pnr1 = ConsoleUtil.readString("Enter First Leg PNR");
        String pnr2 = ConsoleUtil.readString("Enter Second Leg PNR");
        try {
            ConnectingJourney cj = replacementBookingService.linkExistingPnrs(passenger.getUsername(), pnr1, pnr2);
            ConsoleUtil.printSuccess("PNRs linked! Journey ID: " + cj.getJourneyId() + " | Status: " + cj.getJourneyStatus());
        } catch (BookingService.BookingException e) {
            ConsoleUtil.printError("Linking failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private void handleViewConnectingJourneys(Passenger passenger) {
        ConsoleUtil.printSubHeader("My Connecting Journeys");
        List<ConnectingJourney> list = replacementBookingService.getJourneysForUser(passenger.getUsername());
        if (list.isEmpty()) {
            ConsoleUtil.printInfo("No connecting journeys found.");
        } else {
            for (ConnectingJourney j : list) {
                String live = JourneyMonitor.evaluateJourneyStatus(j, bookingService, statusService);
                Booking b1 = bookingService.getPnrStatus(j.getFirstPnr());
                Booking b2 = bookingService.getPnrStatus(j.getSecondPnr());
                String routeStr = (b1 != null && b2 != null)
                        ? (b1.getSourceCity() + " -> " + b1.getDestinationCity() + " -> " + b2.getDestinationCity())
                        : "N/A";
                System.out.printf("Journey ID: %d | %s | PNR1: %s | PNR2: %s | Status: %s%n",
                        j.getJourneyId(), routeStr, j.getFirstPnr(), j.getSecondPnr(), live);
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private void handleCheckJourneyRisk(Passenger passenger) {
        ConsoleUtil.printSubHeader("Check Connecting Journey Risk");
        int jid = ConsoleUtil.readInt("Enter Journey ID", 1, 1000000);
        ConnectingJourney j = replacementBookingService.getJourneyById(jid);
        if (j == null || !j.getUsername().equalsIgnoreCase(passenger.getUsername())) {
            ConsoleUtil.printError("Connecting journey not found for your account.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String live = JourneyMonitor.evaluateJourneyStatus(j, bookingService, statusService);
        Booking b1 = bookingService.getPnrStatus(j.getFirstPnr());
        Booking b2 = bookingService.getPnrStatus(j.getSecondPnr());
        System.out.println("Journey ID     : " + j.getJourneyId());
        System.out.println("Current Status : " + live);
        if (b1 != null && b2 != null) {
            System.out.println("Leg 1: " + b1);
            System.out.println("Leg 2: " + b2);
            if ("DISRUPTED".equals(live) || "AT RISK".equals(live)) {
                System.out.println("Reason: " + JourneyMonitor.buildDisruptionReason(b1, b2, bookingService, statusService));
            }
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private void handleFindAndRecover(Passenger passenger) {
        ConsoleUtil.printSubHeader("Find and Recover Disrupted Journey");
        int jid = ConsoleUtil.readInt("Enter Disrupted Journey ID", 1, 1000000);
        ConnectingJourney j = replacementBookingService.getJourneyById(jid);
        if (j == null || !j.getUsername().equalsIgnoreCase(passenger.getUsername())) {
            ConsoleUtil.printError("Connecting journey not found for your account.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String live = JourneyMonitor.evaluateJourneyStatus(j, bookingService, statusService);
        if (!"DISRUPTED".equals(live) && !"AT RISK".equals(live)) {
            ConsoleUtil.printInfo("Journey ID " + jid + " has status " + live + " and does not require recovery.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        Booking affected = replacementBookingService.identifyAffectedLeg(j);
        Booking first = bookingService.getPnrStatus(j.getFirstPnr());
        Booking second = bookingService.getPnrStatus(j.getSecondPnr());
        if (affected == null || first == null || second == null) {
            ConsoleUtil.printError("Unable to inspect affected booking.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }

        List<RecoveryPlan> plans = new ArrayList<>();
        if (affected == first) {
            LocalDateTime earliestFirst = LocalDate.parse(first.getTravelDate()).atStartOfDay();
            boolean secondCancelled = bookingService.isTrainCancelled(second.getTrain().getTrainNumber(), second.getTravelDate())
                    || "CANCELLED".equalsIgnoreCase(second.getStatus());
            if (!secondCancelled && !first.getPnr().equals(second.getPnr())) {
                LocalDateTime dep2 = JourneyMonitor.getExpectedStopTime(second.getTrain(), second.getTravelDate(),
                        second.getSourceCity(), false, statusService);
                List<RecoveryPlan> leg1Plans = alternativeJourneyService.findRecoveryPlans(
                        first.getSourceCity(), first.getDestinationCity(), earliestFirst,
                        first.getTravelClass(), first.getPassengers(), first.getTrain().getTrainNumber());
                for (RecoveryPlan p : leg1Plans) {
                    if (dep2 != null && !p.arrivalTime.plusMinutes(JourneyMonitor.MIN_TRANSFER_MINUTES).isAfter(dep2)) {
                        plans.add(p);
                    }
                }
            }
            if (plans.isEmpty()) {
                plans = alternativeJourneyService.findRecoveryPlans(
                        first.getSourceCity(), second.getDestinationCity(), earliestFirst,
                        first.getTravelClass(), first.getPassengers(), first.getTrain().getTrainNumber());
            }
        } else {
            LocalDateTime arr1 = JourneyMonitor.getExpectedStopTime(first.getTrain(), first.getTravelDate(),
                    first.getDestinationCity(), true, statusService);
            LocalDateTime earliest = arr1 != null ? arr1.plusMinutes(JourneyMonitor.MIN_TRANSFER_MINUTES)
                    : LocalDate.parse(affected.getTravelDate()).atStartOfDay();
            plans = alternativeJourneyService.findRecoveryPlans(
                    affected.getSourceCity(), affected.getDestinationCity(), earliest,
                    affected.getTravelClass(), affected.getPassengers(), affected.getTrain().getTrainNumber());
        }

        if (plans.isEmpty()) {
            ConsoleUtil.printInfo("No suitable recovery alternatives with confirmed seats found within 48 hours. Original bookings preserved.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        System.out.println("\n======= AVAILABLE RECOVERY PLANS =======");
        for (int i = 0; i < plans.size(); i++) {
            plans.get(i).display(i + 1);
        }
        int sel = ConsoleUtil.readInt("Select recovery plan (0 to cancel)", 0, plans.size());
        if (sel == 0) {
            return;
        }
        RecoveryPlan chosen = plans.get(sel - 1);
        RecoveryFareCalculator.FareBreakdown breakdown = replacementBookingService.calculateRecoveryBreakdown(j, chosen);
        RecoveryFareCalculator.printSummary(breakdown);

        String confirm = ConsoleUtil.readString("Confirm replacement? (YES/NO)");
        if (!"YES".equalsIgnoreCase(confirm)) {
            ConsoleUtil.printInfo("Recovery cancelled. Original bookings preserved.");
            ConsoleUtil.pressEnterToContinue();
            return;
        }
        String method = breakdown.additionalPayment > 0 ? readPaymentMethod() : "UPI";
        try {
            RecoveryPaymentService.RecoveryRecord rec = replacementBookingService.executeRecovery(j, chosen, method);
            ConsoleUtil.printSuccess("Journey recovered successfully! Recovery ID: " + rec.recoveryId);
            System.out.println("Replacement PNR(s): " + String.join(", ", rec.replacementPnrs));
        } catch (BookingService.BookingException e) {
            ConsoleUtil.printError("Recovery failed: " + e.getMessage());
        }
        ConsoleUtil.pressEnterToContinue();
    }

    private void handleViewRecoveryHistory(Passenger passenger) {
        ConsoleUtil.printSubHeader("RailRescue Recovery History");
        List<RecoveryPaymentService.RecoveryRecord> all = recoveryPaymentService.getAllRecords();
        boolean found = false;
        for (RecoveryPaymentService.RecoveryRecord rec : all) {
            ConnectingJourney j = replacementBookingService.getJourneyById(rec.journeyId);
            if (j == null || !j.getUsername().equalsIgnoreCase(passenger.getUsername())) {
                continue;
            }
            found = true;
            Booking oldB = bookingService.getPnrStatus(rec.affectedPnr);
            String oldTrain = oldB != null ? oldB.getTrain().getTrainNumber() : "N/A";
            System.out.println("----------------------------------------");
            System.out.println("Journey ID         : " + rec.journeyId);
            System.out.println("Affected PNR       : " + rec.affectedPnr + " (Train " + oldTrain + ")");
            System.out.println("Replacement PNR(s) : " + String.join(", ", rec.replacementPnrs));
            System.out.println("Reason             : " + rec.disruptionReason);
            System.out.printf("Original Fare      : Rs. %.2f | Refund: Rs. %.2f | Additional Paid: Rs. %.2f%n",
                    rec.originalFare, rec.refundAmount, rec.additionalPayment);
            System.out.println("Recovered At       : " + rec.recoveredAt + " | Status: " + rec.recoveryStatus);
        }
        if (!found) {
            ConsoleUtil.printInfo("No RailRescue recovery history found.");
        }
        ConsoleUtil.pressEnterToContinue();
    }

    public void handleAdminRailRescueReport() {
        ConsoleUtil.printSubHeader("Admin: RailRescue Disrupted & Recovered Journeys");
        List<ConnectingJourney> all = replacementBookingService.getAllJourneys();
        if (all.isEmpty()) {
            ConsoleUtil.printInfo("No connecting journeys recorded.");
        } else {
            for (ConnectingJourney j : all) {
                String live = JourneyMonitor.evaluateJourneyStatus(j, bookingService, statusService);
                System.out.printf("Journey ID: %d | User: %s | PNR1: %s | PNR2: %s | Status: %s%n",
                        j.getJourneyId(), j.getUsername(), j.getFirstPnr(), j.getSecondPnr(), live);
            }
        }
        recoveryPaymentService.printAdminSummary();
        ConsoleUtil.pressEnterToContinue();
    }
}
