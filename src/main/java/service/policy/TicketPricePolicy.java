package service.policy;

import model.Seat;

public interface TicketPricePolicy {
    double calculatePrice(double basePrice, Seat seat);
}
