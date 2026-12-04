package demo.slice.contracts;

import java.util.UUID;

/**
 * Every message on the bus belongs to exactly one order. Commands go to one participant,
 * events announce facts that anyone may react to.
 */
public sealed interface PizzaMessage permits Command, Event {

    UUID orderId();
}
