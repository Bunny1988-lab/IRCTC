package com.irctc.divi;

public class FoodOrder {
    public String pnr;
    public final String item;
    public String status="QUEUED";
    public String reference="";
    public int price;
    public FoodOrder(String pnr,String item) {
        this.pnr=pnr;
        this.item=item;
    }
}
