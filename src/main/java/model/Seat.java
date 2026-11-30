package model;

public class Seat {
    public enum SeatType {
        STANDARD(0), VIP(30000), COUPLE(60000);

        private final double surcharge;
        SeatType(double surcharge) { this.surcharge = surcharge; }
        public double getSurcharge() { return surcharge; }
    }

    private String seatId;
    private String seatNumber;
    private SeatType seatType;
    private boolean isBooked;

    public Seat(String seatId, String seatNumber, SeatType seatType) {
        this.seatId = seatId;
        this.seatNumber = seatNumber;
        this.seatType = seatType;
        this.isBooked = false;
    }

    public String getSeatId() { return seatId; }
    public String getSeatNumber() { return seatNumber; }
    public SeatType getSeatType() { return seatType; }
    public boolean isBooked() { return isBooked; }
    public void setBooked(boolean booked) { isBooked = booked; }

    /** Zones run front-to-back: VIP nearest the screen, then COUPLE, then STANDARD. */
    public int getZoneOrder() {
        return switch (seatType) {
            case VIP -> 0;
            case COUPLE -> 1;
            default -> 2;
        };
    }

    public String getZoneLabel() {
        return switch (seatType) {
            case VIP -> "VIP ZONE — nearest the screen";
            case COUPLE -> "COUPLE ZONE — two guests";
            default -> "STANDARD ZONE";
        };
    }

    @Override
    public String toString() {
        return String.format("%s (%s - %s)", seatNumber, seatType, isBooked ? "Booked" : "Available");
    }
}
