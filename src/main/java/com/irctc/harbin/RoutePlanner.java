package com.irctc.harbin;

import com.irctc.aditya.FareCalculator;
import com.irctc.harbin.Coach;
import com.irctc.jyot.Train;
import java.util.List;

public class RoutePlanner {
    public void compare(List<Train> trains, String from, String to, String type, int age) {
        double cheapest=Double.MAX_VALUE;
        String best="";
        for (Train train : trains) {
            boolean available=false;
            for (com.irctc.harbin.Coach coach : train.getCoaches()) if (coach.getTravelClass().equals(type)) available=true;
            if (!available || !train.getRoute().isCityBefore(from,to)) continue;
            double distance=train.getRoute().getDistanceBetween(from,to);
            double fare=FareCalculator.calculateFare(type,distance,age);
            System.out.printf("%s | %.0f km | Normal Rs. %.2f | Tatkal Rs. %.2f%n",train.getTrainNumber(),distance,fare,fare+100);
            if (fare<cheapest) {
                cheapest=fare;
                best=train.getTrainNumber();
            }
        }
        if (best.isEmpty()) System.out.println("No matching train.");
        else System.out.println("Lowest estimated fare: "+best);
    }
}
