package demo.slice.kitchen;

import demo.slice.contracts.OrderItem;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/kitchen")
class KitchenController {

    private final TicketRepository tickets;
    private final KitchenProperties properties;
    private final Clock clock;

    KitchenController(TicketRepository tickets, KitchenProperties properties, Clock clock) {
        this.tickets = tickets;
        this.properties = properties;
        this.clock = clock;
    }

    /** The board. serverTime lets the browser draw oven progress without trusting its own clock. */
    @GetMapping("/tickets")
    @Transactional(readOnly = true)
    Board board() {
        Instant now = Instant.now(clock);
        var open = EnumSet.of(Ticket.Status.QUEUED, Ticket.Status.BAKING, Ticket.Status.READY);
        return new Board(properties.ovens(), now,
                tickets.findBoard(open, now.minus(Duration.ofMinutes(2))).stream().map(TicketView::of).toList());
    }

    record Board(int ovens, Instant serverTime, List<TicketView> tickets) {
    }

    record TicketView(UUID id, UUID orderId, List<OrderItem> items, Ticket.Status status, Integer oven,
            long bakeMillis, Instant receivedAt, Instant startedAt, Instant readyAt, Instant pickedUpAt,
            List<String> missingIngredients, Instant rejectedAt) {

        static TicketView of(Ticket t) {
            return new TicketView(t.getId(), t.getOrderId(), t.getItems(), t.getStatus(), t.getOven(),
                    t.getBakeMillis(), t.getReceivedAt(), t.getStartedAt(), t.getReadyAt(), t.getPickedUpAt(),
                    t.getMissingIngredients(), t.getRejectedAt());
        }
    }
}
