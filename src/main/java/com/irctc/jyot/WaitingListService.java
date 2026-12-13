package com.irctc.jyot;

import com.irctc.harbin.Booking;
import com.irctc.harbin.BookingService;
import com.irctc.harbin.DateSeatInventory;
import com.irctc.harbin.Seat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;

public class WaitingListService {
    private final LinkedList<WaitingListEntry> queue=new LinkedList<>();
    public void add(WaitingListEntry entry) {
        queue.add(entry);
        updateRac();
    }

    private void updateRac() {
        java.util.HashMap<String,Integer> counts = new java.util.HashMap<>();
        for (WaitingListEntry e : queue) {
            Booking b = e.booking;
            String key = b.getTrain().getTrainNumber()+":"+b.getTravelDate()+":"+b.getTravelClass();
            int count = 0;
            if (counts.containsKey(key)) count = counts.get(key);
            String status = "WAITING";
            if (!e.tatkal && e.passengers.size()==1 && count<2) {
                status="RAC";
                counts.put(key,count+1);
            }
            b.setStatus(status);
        }
    }

    public int position(String pnr) {
        WaitingListEntry target = null;
        for (WaitingListEntry e : queue) if (e.booking.getPnr().equals(pnr)) target=e;
        if (target==null) return 0;
        int position=0;
        for (WaitingListEntry e : queue) {
            if (e.tatkal==target.tatkal && e.booking.getTrain().getTrainNumber().equals(target.booking.getTrain().getTrainNumber())
            && e.booking.getTravelDate().equals(target.booking.getTravelDate()) && e.booking.getTravelClass().equals(target.booking.getTravelClass())) position++;
            if (e==target) return position;
        }
        return 0;
    }

    public void remove(String pnr) {
        Iterator<WaitingListEntry> iterator = queue.iterator();
        while (iterator.hasNext()) {
            WaitingListEntry entry = iterator.next();
            if (entry.booking.getPnr().equals(pnr)) {
                iterator.remove();
            }
        }
    }

    public void confirm(DateSeatInventory inventory) {
        java.util.HashSet<String> blocked=new java.util.HashSet<>();
        Iterator<WaitingListEntry> it=queue.iterator();
        while(it.hasNext()) {
            WaitingListEntry e=it.next();
            Booking b=e.booking;
            String key=b.getTrain().getTrainNumber()+":"+b.getTravelDate()+":"+b.getTravelClass()+":"+e.tatkal;
            if (blocked.contains(key)) continue;
            
            ArrayList<Seat> free=new ArrayList<>();
            for(Seat s:inventory.seats(b.getTrain(),b.getTravelDate(),b.getTravelClass(),e.tatkal)) if(!s.isBooked()) free.add(s);
            if(free.size()<e.passengers.size()) {
                blocked.add(key);
                continue;
            }
            for(BookingService.PassengerInput passenger:e.passengers) {
                Seat chosen=free.get(0);
                for(Seat s:free) if(s.getBerthType().equalsIgnoreCase(passenger.getPreference())) {
                    chosen=s;
                    break;
                }
                chosen.book(passenger.getName());
                b.addAllocatedSeat(chosen);
                free.remove(chosen);
            }
            b.setStatus("CONFIRMED");
            it.remove();
            System.out.println("Waiting ticket confirmed: "+b.getPnr());
        }
        updateRac();
    }

    public boolean hasWaiting(Train train,String date,String type,boolean tatkal) {
        for(WaitingListEntry entry:queue) {
            Booking b=entry.booking;
            if(entry.tatkal==tatkal && b.getTrain().getTrainNumber().equals(train.getTrainNumber()) && b.getTravelDate().equals(date) && b.getTravelClass().equals(type)) return true;
        }
        return false;
    }
    public void restore(WaitingListEntry entry) {
        queue.add(entry); // Restore original persisted queue order without new notifications.
    }
}
