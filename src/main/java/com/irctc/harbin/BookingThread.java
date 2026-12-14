package com.irctc.harbin;

import com.irctc.harbin.Ticket;
import com.irctc.harbin.BookingService;
import java.util.List;

public class BookingThread extends Thread {
    private final BookingService service;
    private final String user, train, type, date, from, to;
    private final List<BookingService.PassengerInput> passengers;
    public Ticket ticket;
    public String error;
    public BookingThread(BookingService service,String user,String train,String type,String date,String from,String to,
    List<BookingService.PassengerInput> passengers) {
        this.service=service;
        this.user=user;
        this.train=train;
        this.type=type;
        this.date=date;
        this.from=from;
        this.to=to;
        this.passengers=passengers;
    }

    public void run() {
        try {
            ticket=service.bookTicket(user,train,type,date,from,to,passengers);
        }
        catch (BookingService.BookingException e) {
            error=e.getMessage();
        }
    }
}
