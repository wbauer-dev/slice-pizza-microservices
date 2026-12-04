package demo.slice.platform.outbox;

/**
 * Carries the trace context across the outbox: captured when the message is written (inside the business
 * transaction's span), restored when the relay publishes it later, possibly seconds or minutes after. The
 * consumer's spans then continue the original trace.
 */
public interface TraceContextCarrier {

    /** The W3C {@code traceparent} of the current span, or {@code null} if there is none. */
    String capture();

    /** Runs {@code action} in a span whose parent is the captured context (or plainly, without one). */
    void runWithin(String traceparent, String spanName, String orderId, Runnable action);

    TraceContextCarrier NONE = new TraceContextCarrier() {
        @Override
        public String capture() {
            return null;
        }

        @Override
        public void runWithin(String traceparent, String spanName, String orderId, Runnable action) {
            action.run();
        }
    };
}
