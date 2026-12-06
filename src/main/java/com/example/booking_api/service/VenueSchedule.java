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

    /**
     * Giá/giờ áp dụng cho ô bắt đầu lúc slotStart: giờ vàng (pricingConfig) nếu có, ngược lại giá court.
     * Khung giờ vàng có endTime = 00:00 nghĩa là đến hết ngày (ví dụ 18:00–00:00).
     */
    public static BigDecimal pricePerHourAt(Venue venue, Court court, LocalTime slotStart) {
        if (venue.getPricingConfig() != null) {
            for (PricingRule rule : venue.getPricingConfig()) {
                boolean afterStart = !slotStart.isBefore(rule.getStartTime());
                boolean beforeEnd = LocalTime.MIDNIGHT.equals(rule.getEndTime()) || slotStart.isBefore(rule.getEndTime());
                if (afterStart && beforeEnd) {
                    return rule.getPricePerHour();
                }
            }
        }
        return court.getPricePerHour();
    }

    /**
     * Kiểm tra danh sách khung giờ vàng trước khi lưu. Ném IllegalArgumentException (thông báo tiếng Việt) nếu:
     * giờ bắt đầu >= giờ kết thúc (trừ kết thúc 00:00 = hết ngày), giờ không tròn 30 phút, hoặc các khung chồng nhau.
     */
    public static void validatePricingRules(java.util.List<PricingRule> rules) {
        java.util.List<PricingRule> sorted = new java.util.ArrayList<>(rules);
        sorted.sort(java.util.Comparator.comparing(PricingRule::getStartTime));
        LocalTime prevEnd = null;
        for (PricingRule r : sorted) {
            String label = fmt(r.getStartTime()) + " - " + fmt(r.getEndTime());
            boolean toMidnight = LocalTime.MIDNIGHT.equals(r.getEndTime());
            if (!toMidnight && !r.getStartTime().isBefore(r.getEndTime())) {
                throw new IllegalArgumentException("Khung giờ vàng " + label + ": giờ bắt đầu phải trước giờ kết thúc");
            }
            if (r.getStartTime().getMinute() % 30 != 0 || r.getEndTime().getMinute() % 30 != 0
                    || r.getStartTime().getSecond() != 0 || r.getEndTime().getSecond() != 0) {
                throw new IllegalArgumentException("Khung giờ vàng " + label + ": giờ phải tròn :00 hoặc :30");
            }
            if (prevEnd != null && (LocalTime.MIDNIGHT.equals(prevEnd) || r.getStartTime().isBefore(prevEnd))) {
                throw new IllegalArgumentException("Khung giờ vàng " + label + " bị chồng lên khung khác");
            }
            prevEnd = r.getEndTime();
        }
    }

    private static String fmt(LocalTime t) {
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }
}
