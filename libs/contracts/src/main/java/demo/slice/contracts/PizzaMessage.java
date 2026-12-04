package demo.slice.contracts;

import java.util.UUID;

/**
 * A message on the bus. Commands go to one participant, events announce facts that anyone may react to.
 */
public sealed interface PizzaMessage permits Command, Event {

    /** The order this message is about, or {@code null} for messages that are not about one order. */
    UUID orderId();
}
