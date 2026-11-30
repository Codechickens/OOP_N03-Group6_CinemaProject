package service.policy;

import model.Seat;

public class StudentPricePolicy implements TicketPricePolicy {
    @Override
    public double calculatePrice(double basePrice, Seat seat) {
        return (basePrice * 0.80) + seat.getSeatType().getSurcharge();
    }
}
