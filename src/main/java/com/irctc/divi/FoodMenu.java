package com.irctc.divi;

import java.util.ArrayList;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Scanner;

public class FoodMenu {
    private final ArrayList<FoodItem> items=new ArrayList<>();
    public FoodMenu() {
        add("Veg Thali",120);
        add("Sandwich",60);
        add("Tea",20);
    }

    public void add(String name,int price) {
        if (name.trim().isEmpty() || name.contains(",") || name.contains("\n") || price<=0) throw new IllegalArgumentException("Invalid menu item");
        items.add(new FoodItem(name,price));
    }

    public void show() {
        for(int i=0;i<items.size();i++) System.out.println((i+1)+". "+items.get(i).name+" Rs. "+items.get(i).price);
    }

    public FoodItem get(int number) {
        return items.get(number-1);
    }

    public int size() {
        return items.size();
    }

    public void export() throws IOException {
        try(FileWriter file=new FileWriter("food-menu.csv")) {
            file.write("name,price\n");
            for(FoodItem item:items) file.write(item.name+","+item.price+"\n");
        }
    }

    public void importFile() throws IOException {
        ArrayList<FoodItem> imported=new ArrayList<>();
        try(Scanner scanner=new Scanner(new FileReader("food-menu.csv"))) {
            if (!scanner.hasNextLine() || !scanner.nextLine().equals("name,price")) throw new IllegalArgumentException("Invalid CSV header");
            while(scanner.hasNextLine()) {
                String[] fields=scanner.nextLine().split(",");
                if(fields.length!=2 || fields[0].trim().isEmpty()) throw new IllegalArgumentException("Invalid CSV row");
                int price=Integer.parseInt(fields[1]);
                if(price<=0) throw new IllegalArgumentException("Invalid price");
                imported.add(new FoodItem(fields[0],price));
            }
        }
        if(imported.isEmpty()) throw new IllegalArgumentException("Empty menu");
        items.clear();
        items.addAll(imported);
    }
}
