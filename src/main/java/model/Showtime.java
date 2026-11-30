package model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class Showtime {
    private String showtimeId;
    private Movie movie;
    private CinemaRoom room;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private double basePrice;
    private boolean vipOnly;
    private List<Seat> seats;

    public Showtime(String showtimeId, Movie movie, CinemaRoom room, LocalDateTime startTime, double basePrice) {
        this.showtimeId = showtimeId;
        this.movie = movie;
        this.room = room;
        this.startTime = startTime;
        this.endTime = startTime.plusMinutes(movie.getDurationMinutes());
        this.basePrice = basePrice;
        this.seats = new ArrayList<>();
        for (Seat s : room.getSeats()) {
            this.seats.add(new Seat(s.getSeatId(), s.getSeatNumber(), s.getSeatType()));
        }
    }

    public boolean hasAvailableSeats() {
        return seats.stream().anyMatch(seat -> !seat.isBooked());
    }

    public Seat findSeatByNumber(String seatNumber) {
        return seats.stream()
                .filter(s -> s.getSeatNumber().equalsIgnoreCase(seatNumber))
                .findFirst()
                .orElse(null);
    }

    public String getShowtimeId() { return showtimeId; }
    public Movie getMovie() { return movie; }
    public CinemaRoom getRoom() { return room; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public double getBasePrice() { return basePrice; }
    public boolean isVipOnly() { return vipOnly; }
    public void setVipOnly(boolean vipOnly) { this.vipOnly = vipOnly; }
    public List<Seat> getSeats() { return seats; }

    @Override
    public String toString() {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        return String.format("[%s] %s | %s | %s | %,.0f VND",
                showtimeId, movie.getTitle(), room.getRoomName(), startTime.format(fmt), basePrice);
    }
}
