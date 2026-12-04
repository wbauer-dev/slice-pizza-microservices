package demo.slice.kitchen;

import static org.assertj.core.api.Assertions.assertThat;

import demo.slice.contracts.Event.KitchenReady;
import demo.slice.contracts.Event.KitchenRejected;
import demo.slice.contracts.Event.KitchenStarted;
import demo.slice.contracts.OrderItem;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class OvensTests {

    private static final Function<Ticket, List<String>> NOTHING_MISSING = ticket -> List.of();

    private final Instant t0 = Instant.parse("2026-12-04T18:00:00Z");

    private List<Ticket> queue(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> Ticket.queue(UUID.randomUUID(),
                        List.of(new OrderItem("margherita", Map.of("de", "Margherita"), List.of("tomato"), 1)),
                        Duration.ofSeconds(20), t0.plusSeconds(i)))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    @Test
    void fillsFreeOvensWithTheOldestTickets() {
        var queued = queue(5);

        var events = Ovens.tick(3, List.of(), queued, NOTHING_MISSING, t0);

        assertThat(events).hasSize(3).allMatch(KitchenStarted.class::isInstance);
        assertThat(events).extracting(e -> ((KitchenStarted) e).oven()).containsExactly(1, 2, 3);
        assertThat(queued).extracting(Ticket::getStatus).containsExactly(
                Ticket.Status.BAKING, Ticket.Status.BAKING, Ticket.Status.BAKING, Ticket.Status.QUEUED, Ticket.Status.QUEUED);
    }

    @Test
    void finishedPizzaFreesItsOvenForTheNextTicket() {
        var tickets = queue(4);
        Ovens.tick(3, List.of(), tickets, NOTHING_MISSING, t0);
        var baking = tickets.subList(0, 3);
        var waiting = tickets.subList(3, 4);

        assertThat(Ovens.tick(3, baking, waiting, NOTHING_MISSING, t0.plusSeconds(19))).isEmpty();

        var events = Ovens.tick(3, baking, waiting, NOTHING_MISSING, t0.plusSeconds(20));
        assertThat(events).filteredOn(KitchenReady.class::isInstance).hasSize(3);
        assertThat(events).filteredOn(KitchenStarted.class::isInstance)
                .singleElement().extracting(e -> ((KitchenStarted) e).oven()).isEqualTo(1);
    }

    @Test
    void queuedTicketIsRejectedWhenItsIngredientRanOut() {
        var queued = queue(2);
        var first = queued.get(0);

        var events = Ovens.tick(1, List.of(), queued,
                ticket -> ticket == first ? List.of("mozzarella") : List.of(), t0);

        assertThat(events).hasSize(2);
        assertThat(events.get(0)).isInstanceOfSatisfying(KitchenRejected.class,
                e -> assertThat(e.missingIngredients()).containsExactly("mozzarella"));
        assertThat(events.get(1)).isInstanceOfSatisfying(KitchenStarted.class, e -> assertThat(e.oven()).isEqualTo(1));
        assertThat(first.getStatus()).isEqualTo(Ticket.Status.REJECTED);
    }
}
