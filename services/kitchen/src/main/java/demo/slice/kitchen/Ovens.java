package demo.slice.kitchen;

import demo.slice.contracts.Event;
import demo.slice.contracts.Event.KitchenReady;
import demo.slice.contracts.Event.KitchenRejected;
import demo.slice.contracts.Event.KitchenStarted;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The oven simulation, free of Spring and the database so it can be tested directly: take finished
 * pizzas out, then fill free ovens with the oldest queued tickets. A queued ticket whose ingredients ran out
 * in the meantime is rejected instead of baked.
 */
final class Ovens {

    private Ovens() {
    }

    static List<Event> tick(int ovenCount, List<Ticket> baking, List<Ticket> queued,
            Function<Ticket, List<String>> missingIngredients, Instant now) {
        List<Event> events = new ArrayList<>();

        List<Ticket> stillBaking = new ArrayList<>();
        for (Ticket ticket : baking) {
            if (ticket.isDone(now)) {
                ticket.ready(now);
                events.add(new KitchenReady(ticket.getOrderId()));
            } else {
                stillBaking.add(ticket);
            }
        }

        Set<Integer> busy = stillBaking.stream().map(Ticket::getOven).collect(Collectors.toSet());
        TreeSet<Integer> free = IntStream.rangeClosed(1, ovenCount).boxed()
                .filter(oven -> !busy.contains(oven))
                .collect(Collectors.toCollection(TreeSet::new));

        for (Ticket ticket : queued) {
            if (free.isEmpty()) {
                break;
            }
            List<String> missing = missingIngredients.apply(ticket);
            if (!missing.isEmpty()) {
                ticket.reject(missing, now);
                events.add(new KitchenRejected(ticket.getOrderId(), "missing_ingredients", missing));
                continue;
            }
            int oven = free.pollFirst();
            ticket.startBaking(oven, now);
            events.add(new KitchenStarted(ticket.getOrderId(), oven));
        }
        return events;
    }
}
