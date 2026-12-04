package demo.slice.kitchen;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TicketRepository extends JpaRepository<Ticket, UUID> {

    List<Ticket> findByStatusOrderByReceivedAtAsc(Ticket.Status status);

    Optional<Ticket> findByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    long countByStatus(Ticket.Status status);

    /** Everything the board shows: open tickets plus the ones picked up or rejected recently. */
    @Query("""
            select t from Ticket t
            where t.status in :open
               or (t.status = demo.slice.kitchen.Ticket.Status.PICKED_UP and t.pickedUpAt > :since)
               or (t.status = demo.slice.kitchen.Ticket.Status.REJECTED and t.rejectedAt > :since)
            order by t.receivedAt""")
    List<Ticket> findBoard(Collection<Ticket.Status> open, Instant since);
}
