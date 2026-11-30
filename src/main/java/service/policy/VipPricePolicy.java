package service.policy;

import model.Seat;

public class VipPricePolicy implements TicketPricePolicy {
    @Override
    public double calculatePrice(double basePrice, Seat seat) {
        // VIP customers pay a premium: most expensive tier.
        return (basePrice * 1.20) + seat.getSeatType().getSurcharge();
    }
}
