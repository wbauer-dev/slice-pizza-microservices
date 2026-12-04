package demo.slice.delivery;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CourierRepository extends JpaRepository<Courier, String> {

    List<Courier> findAllByOrderByIdAsc();

    Optional<Courier> findByDeliveryId(UUID deliveryId);

    long countByStatus(Courier.Status status);
}

interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    List<Delivery> findByStatusOrderByCreatedAtAsc(Delivery.Status status);

    Optional<Delivery> findByOrderId(UUID orderId);

    boolean existsByOrderId(UUID orderId);

    long countByStatus(Delivery.Status status);
}
