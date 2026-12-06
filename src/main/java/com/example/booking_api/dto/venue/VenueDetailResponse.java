package com.example.booking_api.dto.venue;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;
import java.math.BigDecimal;

@Data
@Builder
public class VenueDetailResponse {
    private UUID id;
    private String name;
    private String address;
    private String district;
    private String city;
    private String phone;
    private String description;
    private String imageUrl;

    private String bankBin;
    private String bankName;
    private String bankAccountNumber;
    private String bankAccountName;
    
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "HH:mm")
    private java.time.LocalTime openTime;
    
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "HH:mm")
    private java.time.LocalTime closeTime;

    /** Khung giờ vàng (giá riêng theo giờ, áp cho mọi sân con). Rỗng nếu chưa cài. */
    private List<PricingRuleDto> pricingConfig;

    private Boolean isActive;
    private Double avgRating;
    private Long reviewCount;

    private List<CourtItem> courts;
    private List<ReviewItem> reviews;

    @Data
    @Builder
    public static class CourtItem {
        private UUID id;
        private String name;
        private String sport;
        private String imageUrl;
        private BigDecimal pricePerHour;
    }

    @Data
    @Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class ReviewItem {
        private UUID id;
        private Double rating;
        private String comment;
        private String userName;
        private String courtName;
        private String createdAt;
    }
}
