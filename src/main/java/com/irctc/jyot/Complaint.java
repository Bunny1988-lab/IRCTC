package com.irctc.jyot;

public class Complaint {
    public final int id, rating;
    public final String user,pnr,message;
    public String response="OPEN";
    public Complaint(int id,String user,String pnr,String message,int rating) {
        this.id=id;
        this.user=user;
        this.pnr=pnr;
        this.message=message;
        this.rating=rating;
    }

    public String toString() {
        return id+" | "+pnr+" | "+rating+"/5 | "+message+" | "+response;
    }
}
