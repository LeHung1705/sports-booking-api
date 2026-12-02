package com.example.booking_api.controller;

import com.example.booking_api.dto.court.CourtRequest;
import com.example.booking_api.dto.court.CourtResponse;
import com.example.booking_api.service.CourtService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import com.example.booking_api.dto.booking.TimeSlotResponse;
import com.example.booking_api.service.BookingService;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/venues/{venueId}/courts")
@RequiredArgsConstructor
public class CourtController {

    private final CourtService courtService;
    private final BookingService bookingService;

    // 1. Method từ nhánh MAIN: Lấy danh sách Court
    @GetMapping
    public ResponseEntity<List<CourtResponse>> getCourts(
            @PathVariable UUID venueId
    ) {
        return ResponseEntity.ok(courtService.getCourts(venueId));
    }

    // 2. Method từ nhánh MAIN: Lấy chi tiết 1 Court
    // (Tôi đã bổ sung phần body vì nó bị cắt mất trong conflict)
    @GetMapping("/{courtId}")
    public ResponseEntity<CourtResponse> getCourt(
            @PathVariable UUID venueId,
            @PathVariable UUID courtId
    ) {
        return ResponseEntity.ok(courtService.getCourtById(venueId, courtId));
    }

    // 3. Method từ nhánh TEST-FEAT: Xem lịch trống (Availability)
    @PreAuthorize("hasAnyRole('USER', 'OWNER')")
    @GetMapping("/{courtId}/availability")
    public ResponseEntity<List<TimeSlotResponse>> getAvailability(
            @PathVariable UUID venueId,
            @PathVariable UUID courtId,
            @RequestParam("date") @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        // Ideally check if court belongs to venueId
        return ResponseEntity.ok(bookingService.getAvailability(courtId, date));
    }

    // Thêm / sửa / xóa court: chỉ chủ venue (hoặc ADMIN) — kiểm tra trong CourtService
    @PreAuthorize("hasRole('OWNER')")
    @PostMapping
    public ResponseEntity<CourtResponse> createCourt(
            @AuthenticationPrincipal String firebaseUid,
            @PathVariable UUID venueId,
            @Valid @RequestBody CourtRequest request
    ) {
        return ResponseEntity.ok(courtService.createCourt(firebaseUid, venueId, request));
    }

    @PreAuthorize("hasRole('OWNER')")
    @PutMapping("/{courtId}")
    public ResponseEntity<CourtResponse> updateCourt(
            @AuthenticationPrincipal String firebaseUid,
            @PathVariable UUID venueId,
            @PathVariable UUID courtId,
            @Valid @RequestBody CourtRequest request
    ) {
        return ResponseEntity.ok(courtService.updateCourt(firebaseUid, venueId, courtId, request));
    }

    @PreAuthorize("hasRole('OWNER')")
    @DeleteMapping("/{courtId}")
    public ResponseEntity<Void> deleteCourt(
            @AuthenticationPrincipal String firebaseUid,
            @PathVariable UUID venueId,
            @PathVariable UUID courtId
    ) {
        courtService.deleteCourt(firebaseUid, venueId, courtId);
        return ResponseEntity.noContent().build();
    }
}