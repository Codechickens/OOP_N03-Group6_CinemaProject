package model;

import java.util.ArrayList;
import java.util.List;

public class CinemaRoom {
    private String roomId;
    private String roomName;
    private List<Seat> seats;

    public CinemaRoom(String roomId, String roomName) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.seats = new ArrayList<>();
    }

    public void addSeat(Seat seat) {
        seats.add(seat);
    }

    public String getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public List<Seat> getSeats() { return seats; }

    @Override
    public String toString() {
        return roomName + " (" + roomId + ")";
    }
}
