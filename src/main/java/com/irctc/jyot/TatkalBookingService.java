package com.irctc.jyot;

import com.irctc.harbin.BookingService;
import com.irctc.harbin.Ticket;
import java.util.List;

public class TatkalBookingService {

    private final BookingService bookings;

    public TatkalBookingService(BookingService bookings) {
        this.bookings = bookings;
    }
    
    public Ticket book(String user, String train, String type, 
                       String date, String from, String to,
                       List<BookingService.PassengerInput> passengers,
                       String method) throws BookingService.BookingException {

        if (passengers.size() > 4) {
            throw new BookingService.BookingException(
                "Tatkal allows at most four passengers in this demo."
            );
        }

        return bookings.bookTicket(
            user, train, type, date, from, to,
            passengers, true, method
        );
    }
}