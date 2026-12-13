package com.irctc.jyot;

import com.irctc.harbin.BookingService;
import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService.PassengerInput;
import java.util.List;

public class WaitingListEntry {
    public final Booking booking;
    public final List<PassengerInput> passengers;
    public final boolean tatkal;
    public WaitingListEntry(Booking booking,List<PassengerInput> passengers,boolean tatkal) {
        this.booking=booking;
        this.passengers=passengers;
        this.tatkal=tatkal;
    }
}
