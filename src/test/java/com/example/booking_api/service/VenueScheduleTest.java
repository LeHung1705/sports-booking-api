package com.example.booking_api.service;

import com.example.booking_api.entity.Court;
import com.example.booking_api.entity.PricingRule;
import com.example.booking_api.entity.Venue;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Quy ước giờ mở cửa + giá giờ vàng dùng chung cho đặt sân và lịch trống (bug #6, #7). */
class VenueScheduleTest {

    private static final LocalDate DAY = LocalDate.of(2027, 1, 15);

    private static Venue venue(String open, String close) {
        Venue v = new Venue();
        v.setOpenTime(open == null ? null : LocalTime.parse(open));
        v.setCloseTime(close == null ? null : LocalTime.parse(close));
        return v;
    }

    @Test
    void normalHours() {
        Venue v = venue("05:00", "23:00");
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(5, 0), DAY.atTime(6, 0)));
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(22, 0), DAY.atTime(23, 0)));
        assertFalse(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(4, 30), DAY.atTime(5, 30)));
        assertFalse(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(22, 30), DAY.atTime(23, 30)));
        assertFalse(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(2, 0), DAY.atTime(3, 0)));
    }

    @Test
    void nullHours_DefaultTo05To23() {
        Venue v = venue(null, null);
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(5, 0), DAY.atTime(23, 0)));
        assertFalse(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(23, 0), DAY.atTime(23, 30)));
    }

    @Test
    void overnightHours() {
        Venue v = venue("18:00", "02:00");
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(23, 0), DAY.plusDays(1).atTime(1, 0)));
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(1, 0), DAY.atTime(2, 0)));
        assertFalse(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(12, 0), DAY.atTime(13, 0)));
        assertEquals(DAY.plusDays(1).atTime(2, 0), VenueSchedule.windowEnd(v, DAY));
    }

    @Test
    void sameOpenAndClose_Means24h() {
        Venue v = venue("00:00", "00:00");
        assertTrue(VenueSchedule.isWithinOpeningHours(v, DAY.atTime(23, 30), DAY.plusDays(1).atTime(0, 30)));
        assertEquals(DAY.atStartOfDay(), VenueSchedule.windowStart(v, DAY));
        assertEquals(DAY.plusDays(1).atStartOfDay(), VenueSchedule.windowEnd(v, DAY));
    }

    @Test
    void peakPrice() {
        Venue v = venue("05:00", "23:00");
        v.setPricingConfig(List.of(new PricingRule(LocalTime.of(17, 0), LocalTime.of(22, 0), new BigDecimal("200000"))));
        Court c = new Court();
        c.setPricePerHour(new BigDecimal("100000"));
        assertEquals(new BigDecimal("100000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(16, 30)));
        assertEquals(new BigDecimal("200000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(17, 0)));
        assertEquals(new BigDecimal("200000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(21, 30)));
        assertEquals(new BigDecimal("100000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(22, 0)));
    }

    private static PricingRule rule(String start, String end, long price) {
        return new PricingRule(LocalTime.parse(start), LocalTime.parse(end), BigDecimal.valueOf(price));
    }

    @Test
    void goldenHourEndingAtMidnight_AppliesUntilEndOfDay() {
        Venue v = venue("05:00", "00:00");
        v.setPricingConfig(List.of(rule("18:00", "00:00", 200000)));
        Court c = new Court();
        c.setPricePerHour(new BigDecimal("100000"));
        assertEquals(new BigDecimal("100000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(17, 30)));
        assertEquals(new BigDecimal("200000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(18, 0)));
        assertEquals(new BigDecimal("200000"), VenueSchedule.pricePerHourAt(v, c, LocalTime.of(23, 30)));
    }

    @Test
    void validatePricingRules_AcceptsValidAndRejectsBadRules() {
        assertDoesNotThrow(() -> VenueSchedule.validatePricingRules(List.of(
                rule("17:00", "19:00", 150000), rule("19:00", "22:00", 200000), rule("22:00", "00:00", 120000))));
        assertDoesNotThrow(() -> VenueSchedule.validatePricingRules(List.of()));

        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class,
                () -> VenueSchedule.validatePricingRules(List.of(rule("20:00", "18:00", 150000))));
        assertTrue(e1.getMessage().contains("giờ bắt đầu phải trước giờ kết thúc"));

        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class,
                () -> VenueSchedule.validatePricingRules(List.of(rule("17:00", "20:00", 1), rule("19:00", "22:00", 1))));
        assertTrue(e2.getMessage().contains("chồng"));

        IllegalArgumentException e3 = assertThrows(IllegalArgumentException.class,
                () -> VenueSchedule.validatePricingRules(List.of(rule("17:15", "20:00", 1))));
        assertTrue(e3.getMessage().contains(":30"));
    }
}
