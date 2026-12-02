package com.example.booking_api.repository;

import com.example.booking_api.entity.Court;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CourtRepository extends JpaRepository<Court, UUID> {
    List<Court> findByVenueId(UUID venueId);

    /**
     * Khóa dòng court (SELECT ... FOR UPDATE) trong transaction tạo booking,
     * để các request đặt cùng court chạy tuần tự → không thể đặt chồng giờ khi bấm đồng thời.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Court c WHERE c.id = :id")
    Optional<Court> findByIdForUpdate(@Param("id") UUID id);

    interface VenuePriceAgg {
        UUID getVenueId();
        BigDecimal getMinPrice();
        BigDecimal getMaxPrice();
        BigDecimal getAvgPrice();
    }

    @Query("""
            SELECT c.venue.id AS venueId,
                   MIN(c.pricePerHour) AS minPrice,
                   MAX(c.pricePerHour) AS maxPrice,
                   AVG(c.pricePerHour) AS avgPrice
            FROM Court c
            WHERE c.isActive = true
              AND c.venue.id IN :venueIds
            GROUP BY c.venue.id
            """)
    List<VenuePriceAgg> getPriceAggByVenueIds(@Param("venueIds") List<UUID> venueIds);

    long countByVenue_Owner_Id(UUID ownerId);
}
