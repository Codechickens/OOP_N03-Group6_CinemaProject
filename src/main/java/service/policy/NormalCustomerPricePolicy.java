package service.policy;

import model.Seat;

public class NormalCustomerPricePolicy implements TicketPricePolicy {
    @Override
    public double calculatePrice(double basePrice, Seat seat) {
        return basePrice + seat.getSeatType().getSurcharge();
    }
}
