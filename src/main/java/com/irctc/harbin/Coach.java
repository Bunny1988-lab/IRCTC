package com.irctc.harbin;

public class Coach {
    private String coachCode;
    private String travelClass;
    private int rows;
    private int cols;
    private Seat[][] seatGrid;
    public Coach(String coachCode, String travelClass, int rows, int cols) {
        this.coachCode = coachCode;
        this.travelClass = travelClass.toUpperCase();
        this.rows = rows;
        this.cols = cols;
        this.seatGrid = new Seat[rows][cols];
        initializeSeatGrid();
    }

    private void initializeSeatGrid() {
        int seatCounter = 1;
        String[] berthTypes = {
            "LOWER", "MIDDLE", "UPPER", "SIDE_LOWER"
        };
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                String berth = berthTypes[c % berthTypes.length];
                Seat seat = new Seat(seatCounter, berth);
                seatGrid[r][c] = seat;
                seatCounter++;
            }
        }
    }

    public int getTotalSeatCount() {
        return rows * cols;
    }

    public int getAvailableSeatCount() {
        int count = 0;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (!seatGrid[r][c].isBooked()) {
                    count++;
                }
            }
        }
        return count;
    }

    public Seat findNextAvailableSeat() {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (!seatGrid[r][c].isBooked()) {
                    return seatGrid[r][c];
                }
            }
        }
        return null;
    }

    public String getCoachCode() {
        return coachCode;
    }

    public String getTravelClass() {
        return travelClass;
    }
}
