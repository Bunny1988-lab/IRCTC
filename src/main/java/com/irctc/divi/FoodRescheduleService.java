package com.irctc.divi;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

public class FoodRescheduleService {

    public static int migrateOrders(FoodService foodService, String oldPnr, String newPnr, boolean canDeliverOnReplacement) {
        return migrateOrders(null, foodService, oldPnr, newPnr, canDeliverOnReplacement).size();
    }

    public static List<FoodOrder> migrateOrders(Connection conn, FoodService foodService,
                                                String oldPnr, String newPnr, boolean canDeliverOnReplacement) {
        List<FoodOrder> migrated = new ArrayList<>();
        if (foodService == null || oldPnr == null || oldPnr.trim().isEmpty()) {
            return migrated;
        }
        synchronized (foodService) {
            ArrayList<FoodOrder> orders = foodService.getOrdersForPnr(oldPnr.trim());
            if (!canDeliverOnReplacement || newPnr == null || newPnr.trim().isEmpty()) {
                foodService.cancelForTrainCancellation(oldPnr.trim());
                return migrated;
            }
            for (FoodOrder order : orders) {
                if ("DELIVERED".equalsIgnoreCase(order.status) || "CANCELLED".equalsIgnoreCase(order.status)) {
                    continue;
                }
                foodService.transferOrderPnr(conn, order, newPnr.trim());
                migrated.add(order);
            }
        }
        return migrated;
    }
}
