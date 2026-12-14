package com.irctc.harbin;

import java.util.HashMap;
import java.util.ArrayList;
import com.irctc.jyot.Train;

public class DateSeatInventory {
    private final HashMap<String, ArrayList<Seat>> dates = new HashMap<>();
    public ArrayList<Seat> seats(Train train, String date, String type, boolean tatkal) {
        type=type.trim().toUpperCase();
        String key = train.getTrainNumber()+":"+date+":"+type+":"+tatkal;
        if (!dates.containsKey(key)) {
            ArrayList<Seat> list = new ArrayList<>();
            for (Coach coach : train.getCoaches()) {
                if (!coach.getTravelClass().equalsIgnoreCase(type)) continue;
                for (int i=1; i<=coach.getTotalSeatCount(); i++) {
                    if ((i%5==0)!=tatkal) continue;
                    String[] berths={
                        "LOWER","MIDDLE","UPPER","SIDE_LOWER"
                    };
                    Seat seat=new Seat(i,berths[(i-1)%4]);
                    seat.setCoachCode(coach.getCoachCode());
                    list.add(seat);
                }
            }
            dates.put(key,list);
        }
        return dates.get(key);
    }
}
