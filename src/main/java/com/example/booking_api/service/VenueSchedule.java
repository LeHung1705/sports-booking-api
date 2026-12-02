package com.example.booking_api.service;

import com.example.booking_api.entity.Court;
import com.example.booking_api.entity.PricingRule;
import com.example.booking_api.entity.Venue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Giờ mở cửa + giá theo khung giờ của venue — dùng chung cho tạo booking và lịch trống,
 * để giá hiển thị trên lịch luôn khớp với giá bị tính khi đặt.
 *
 * Quy ước giờ mở cửa:
 *  - openTime / closeTime null → mặc định 05:00–23:00 (như lịch trống trước đây).
 *  - closeTime > openTime → mở trong ngày (vd 05:00–23:00).
 *  - closeTime < openTime → mở qua đêm (vd 18:00–02:00 hôm sau).
 *  - closeTime == openTime → mở 24/24.
 */
public final class VenueSchedule {

    public static final LocalTime DEFAULT_OPEN = LocalTime.of(5, 0);
    public static final LocalTime DEFAULT_CLOSE = LocalTime.of(23, 0);

    private VenueSchedule() {}

    public static LocalTime openTime(Venue v) {
        return v.getOpenTime() != null ? v.getOpenTime() : DEFAULT_OPEN;
    }

    public static LocalTime closeTime(Venue v) {
        return v.getCloseTime() != null ? v.getCloseTime() : DEFAULT_CLOSE;
    }

    public static boolean isOpen24h(Venue v) {
        return openTime(v).equals(closeTime(v));
    }

    /** Khung giờ hoạt động [start, end) của "ngày hoạt động" date. */
    public static LocalDateTime windowStart(Venue v, LocalDate date) {
        return date.atTime(openTime(v));
    }

    public static LocalDateTime windowEnd(Venue v, LocalDate date) {
        LocalTime open = openTime(v), close = closeTime(v);
        return close.isAfter(open) ? date.atTime(close) : date.plusDays(1).atTime(close);
    }

    /** Booking [start, end) có nằm trọn trong giờ mở cửa không. */
    public static boolean isWithinOpeningHours(Venue v, LocalDateTime start, LocalDateTime end) {
        if (isOpen24h(v)) return true;
        // Với venue mở qua đêm, booking lúc 01:00 thuộc ngày hoạt động của hôm trước
        for (LocalDate day : new LocalDate[]{start.toLocalDate(), start.toLocalDate().minusDays(1)}) {
            if (!start.isBefore(windowStart(v, day)) && !end.isAfter(windowEnd(v, day))) return true;
        }
        return false;
    }

    /** Giá/giờ áp dụng cho ô bắt đầu lúc slotStart: giờ vàng (pricingConfig) nếu có, ngược lại giá court. */
    public static BigDecimal pricePerHourAt(Venue venue, Court court, LocalTime slotStart) {
        if (venue.getPricingConfig() != null) {
            for (PricingRule rule : venue.getPricingConfig()) {
                if (!slotStart.isBefore(rule.getStartTime()) && slotStart.isBefore(rule.getEndTime())) {
                    return rule.getPricePerHour();
                }
            }
        }
        return court.getPricePerHour();
    }
}
