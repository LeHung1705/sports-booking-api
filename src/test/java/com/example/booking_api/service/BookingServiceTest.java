package com.example.booking_api.service;

import com.example.booking_api.dto.booking.*;
import com.example.booking_api.entity.*;
import com.example.booking_api.entity.enums.BookingStatus;
import com.example.booking_api.entity.enums.PaymentStatus;
import com.example.booking_api.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CourtRepository courtRepository;

    @Mock
    private VoucherRepository voucherRepository;

    @Mock
    private VoucherRedemptionRepository voucherRedemptionRepository;

    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Mock
    private org.springframework.scheduling.TaskScheduler taskScheduler;

    @InjectMocks
    private BookingService bookingService;

    private User testUser;
    private Court testCourt;
    private Venue testVenue;
    private Booking testBooking;
    private UUID bookingId;

    @BeforeEach
    void setUp() {
        bookingId = UUID.randomUUID();

        testUser = new User();
        testUser.setId(UUID.randomUUID());
        testUser.setFirebaseUid("test_firebase_uid_123");
        testUser.setEmail("test@example.com");
        testUser.setFullName("Test User");

        testVenue = new Venue();
        testVenue.setId(UUID.randomUUID());
        testVenue.setName("Test Venue");
        testVenue.setBankBin("970423");
        testVenue.setBankAccountNumber("1234567890");
        testVenue.setBankAccountName("Test Account");
        testVenue.setOwner(testUser);
        testVenue.setIsActive(true);                       // đã được admin duyệt
        testVenue.setOpenTime(java.time.LocalTime.MIDNIGHT);  // mở 24/24 → các test dùng giờ tương đối (now+2h)
        testVenue.setCloseTime(java.time.LocalTime.MIDNIGHT); // không phụ thuộc giờ chạy test

        testCourt = new Court();
        testCourt.setId(UUID.randomUUID());
        testCourt.setVenue(testVenue);
        testCourt.setName("Court 1");
        testCourt.setPricePerHour(new BigDecimal("200000.00"));
        testCourt.setIsActive(true);

        testBooking = new Booking();
        testBooking.setId(bookingId);
        testBooking.setUser(testUser);
        testBooking.setCourt(testCourt);
        testBooking.setStartTime(LocalDateTime.now().plusHours(3));
        testBooking.setEndTime(LocalDateTime.now().plusHours(4));
        testBooking.setTotalAmount(new BigDecimal("200000.00"));
        testBooking.setDepositAmount(new BigDecimal("60000.00")); // 30%
        testBooking.setStatus(BookingStatus.PENDING_PAYMENT);
        testBooking.setCreatedAt(LocalDateTime.now());
        testBooking.setUpdatedAt(LocalDateTime.now());
    }

    // Test 1: Create Booking Success
    @Test
    void createBooking_Success() {
        // Arrange
        BookingCreateRequest request = new BookingCreateRequest();
        request.setCourtId(testCourt.getId());
        request.setStartTime(LocalDateTime.now().plusHours(2));
        request.setEndTime(LocalDateTime.now().plusHours(3));
        request.setPaymentOption("DEPOSIT");

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(courtRepository.findByIdForUpdate(testCourt.getId()))
                .thenReturn(Optional.of(testCourt));
        when(bookingRepository.countOverlappingBookings(any(), any(), any()))
                .thenReturn(0L);
        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(invocation -> {
                    Booking booking = invocation.getArgument(0);
                    booking.setId(UUID.randomUUID());
                    booking.setStatus(BookingStatus.PENDING_PAYMENT);
                    return booking;
                });

        // Act
        BookingCreateResponse response = bookingService.createBooking("test_firebase_uid_123", request);

        // Assert
        assertNotNull(response);
        assertNotNull(response.getId());
        assertEquals(BookingStatus.PENDING_PAYMENT, response.getStatus());
        assertTrue(response.getTotalAmount().compareTo(BigDecimal.ZERO) > 0);
        verify(bookingRepository, times(1)).save(any(Booking.class));
    }

    // Test 2: Create Booking - Court Not Found
    @Test
    void createBooking_CourtNotFound() {
        // Arrange
        BookingCreateRequest request = new BookingCreateRequest();
        request.setCourtId(UUID.randomUUID());
        request.setStartTime(LocalDateTime.now().plusHours(2));
        request.setEndTime(LocalDateTime.now().plusHours(3));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(courtRepository.findByIdForUpdate(any(UUID.class)))
                .thenReturn(Optional.empty());

        // Act & Assert
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            bookingService.createBooking("test_firebase_uid_123", request);
        });

        assertTrue(exception.getMessage().contains("Court not found"));
    }

    // Test 3: Create Booking - Time Overlap
    @Test
    void createBooking_TimeOverlap() {
        // Arrange
        BookingCreateRequest request = new BookingCreateRequest();
        request.setCourtId(testCourt.getId());
        request.setStartTime(LocalDateTime.now().plusHours(2));
        request.setEndTime(LocalDateTime.now().plusHours(3));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(courtRepository.findByIdForUpdate(testCourt.getId()))
                .thenReturn(Optional.of(testCourt));
        when(bookingRepository.countOverlappingBookings(any(), any(), any()))
                .thenReturn(1L);

        // Act & Assert
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            bookingService.createBooking("test_firebase_uid_123", request);
        });

        assertEquals("TIME_OVERLAP", exception.getMessage());
    }

    // Test 4: Get Availability Success
    @Test
    void getAvailability_Success() {
        // Arrange
        UUID courtId = testCourt.getId();
        LocalDate date = LocalDate.now().plusDays(1);

        when(courtRepository.findById(courtId))
                .thenReturn(Optional.of(testCourt));
        when(bookingRepository.findByCourtAndDateRange(eq(courtId), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(Collections.emptyList());

        // Act
        List<TimeSlotResponse> slots = bookingService.getAvailability(courtId, date);

        // Assert
        assertNotNull(slots);
        assertFalse(slots.isEmpty());
        // Should have slots from 5:00 to 23:00
        assertTrue(slots.size() >= 20);
    }

    // Test 5: Cancel Booking Success (More than 6 hours) - FIXED
    @Test
    void cancelBooking_Success_FullRefund() {
        // Arrange
        BookingCancelRequest cancelRequest = new BookingCancelRequest();
        cancelRequest.setCancelReason("Change of plans");
        cancelRequest.setBankName("VCB");
        cancelRequest.setAccountNumber("1234567890");
        cancelRequest.setAccountHolderName("Test User");

        // Set booking start time more than 6 hours from now
        testBooking.setStartTime(LocalDateTime.now().plusHours(7));
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setDepositAmount(new BigDecimal("60000.00"));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act
        BookingCancelResponse response = bookingService.cancelBooking("test_firebase_uid_123", bookingId, cancelRequest);

        // Assert
        assertNotNull(response);
        assertEquals(BookingStatus.REFUND_PENDING, response.getStatus());
        // So sánh với scale 2
        assertEquals(new BigDecimal("60000.00"), response.getRefundAmount());
    }

    // Test 6: Cancel Booking - 50% Refund (2-6 hours)
    @Test
    void cancelBooking_PartialRefund() {
        // Arrange
        BookingCancelRequest cancelRequest = new BookingCancelRequest();
        cancelRequest.setCancelReason("Emergency");
        cancelRequest.setBankName("VCB");
        cancelRequest.setAccountNumber("1234567890");
        cancelRequest.setAccountHolderName("Test User");

        // Set booking start time 3 hours from now (50% refund)
        testBooking.setStartTime(LocalDateTime.now().plusHours(3));
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setDepositAmount(new BigDecimal("60000.00"));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act
        BookingCancelResponse response = bookingService.cancelBooking("test_firebase_uid_123", bookingId, cancelRequest);

        // Assert - FIXED
        assertNotNull(response);
        assertEquals(BookingStatus.REFUND_PENDING, response.getStatus());
        // 50% of 60000 = 30000
        assertEquals(new BigDecimal("30000.00"), response.getRefundAmount());
    }

    // Test 7: Cancel Booking - No Refund (Less than 2 hours)
    @Test
    void cancelBooking_NoRefund() {
        // Arrange
        BookingCancelRequest cancelRequest = new BookingCancelRequest();
        cancelRequest.setCancelReason("Too late");
        cancelRequest.setBankName("VCB");
        cancelRequest.setAccountNumber("1234567890");
        cancelRequest.setAccountHolderName("Test User");

        // Set booking start time 1 hour from now (0% refund)
        testBooking.setStartTime(LocalDateTime.now().plusHours(1));
        testBooking.setStatus(BookingStatus.CONFIRMED);
        testBooking.setDepositAmount(new BigDecimal("60000.00"));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act
        BookingCancelResponse response = bookingService.cancelBooking("test_firebase_uid_123", bookingId, cancelRequest);

        // Assert
        assertNotNull(response);
        assertEquals(BookingStatus.CANCELED, response.getStatus());
        assertEquals(BigDecimal.ZERO.setScale(2), response.getRefundAmount());
    }

    // Test 8: Cancel Booking - Already Canceled
    @Test
    void cancelBooking_AlreadyCanceled() {
        // Arrange
        BookingCancelRequest cancelRequest = new BookingCancelRequest();
        cancelRequest.setCancelReason("Test");

        testBooking.setStatus(BookingStatus.CANCELED);

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act & Assert
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            bookingService.cancelBooking("test_firebase_uid_123", bookingId, cancelRequest);
        });

        assertEquals("ALREADY_CANCELED", exception.getMessage());
    }

    // Test 9: Get Booking Detail Success
    @Test
    void getBookingDetail_Success() {
        // Arrange
        Payment payment = new Payment();
        payment.setId(UUID.randomUUID());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setAmount(new BigDecimal("200000.00"));

        testBooking.setPayment(payment);

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findDetailById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act
        BookingDetailResponse response = bookingService.getBookingDetail("test_firebase_uid_123", bookingId);

        // Assert
        assertNotNull(response);
        assertEquals(bookingId, response.getId());
        assertEquals(testVenue.getName(), response.getVenue());
        assertEquals(testCourt.getName(), response.getCourt());
    }

    // Test 10: Get Booking Detail - Forbidden
    @Test
    void getBookingDetail_Forbidden() {
        // Arrange
        User otherUser = new User();
        otherUser.setId(UUID.randomUUID());
        otherUser.setFirebaseUid("other_user");

        when(userRepository.findByFirebaseUid("other_user"))
                .thenReturn(Optional.of(otherUser));
        when(bookingRepository.findDetailById(bookingId))
                .thenReturn(Optional.of(testBooking));

        // Act & Assert
        SecurityException exception = assertThrows(SecurityException.class, () -> {
            bookingService.getBookingDetail("other_user", bookingId);
        });

        assertEquals("FORBIDDEN", exception.getMessage());
    }

    // Test 11: Apply Voucher Success
    @Test
    void applyVoucher_Success() {
        // Arrange
        Voucher voucher = new Voucher();
        voucher.setId(UUID.randomUUID());
        voucher.setCode("TEST10");
        voucher.setType(com.example.booking_api.entity.enums.VoucherType.FIXED);
        voucher.setValue(new BigDecimal("10000.00"));
        voucher.setMinOrderAmount(new BigDecimal("50000.00"));
        voucher.setActive(true);
        voucher.setUsedCount(0);
        voucher.setOwner(testUser);

        BookingApplyVoucherRequest request = new BookingApplyVoucherRequest();
        request.setVoucherCode("TEST10");

        testBooking.setStatus(BookingStatus.PENDING);

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));
        when(voucherRedemptionRepository.existsByBooking_Id(bookingId))
                .thenReturn(false);
        when(voucherRepository.findByCodeIgnoreCase("TEST10"))
                .thenReturn(Optional.of(voucher));
        when(voucherRepository.save(any(Voucher.class)))
                .thenReturn(voucher);
        when(bookingRepository.save(any(Booking.class)))
                .thenReturn(testBooking);
        when(voucherRedemptionRepository.save(any(VoucherRedemption.class)))
                .thenReturn(new VoucherRedemption());

        // Act
        BookingApplyVoucherResponse response = bookingService.applyVoucher("test_firebase_uid_123", bookingId, request);

        // Assert
        assertNotNull(response);
        assertEquals("TEST10", response.getVoucherCode());
        assertEquals(new BigDecimal("10000.00"), response.getDiscountValue());
    }

    // Test 12: Apply Voucher - Already Applied
    @Test
    void applyVoucher_AlreadyApplied() {
        // Arrange
        BookingApplyVoucherRequest request = new BookingApplyVoucherRequest();
        request.setVoucherCode("TEST10");

        when(userRepository.findByFirebaseUid("test_firebase_uid_123"))
                .thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId))
                .thenReturn(Optional.of(testBooking));
        when(voucherRedemptionRepository.existsByBooking_Id(bookingId))
                .thenReturn(true);

        // Act & Assert
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            bookingService.applyVoucher("test_firebase_uid_123", bookingId, request);
        });

        assertEquals("VOUCHER_ALREADY_APPLIED", exception.getMessage());
    }

    // ===== Bug #2: voucher phải tính lại số tiền khách cần chuyển (depositAmount) =====

    private Voucher percentVoucher(String code, String percent) {
        Voucher v = new Voucher();
        v.setId(UUID.randomUUID());
        v.setCode(code);
        v.setType(com.example.booking_api.entity.enums.VoucherType.PERCENT);
        v.setValue(new BigDecimal(percent));
        v.setMinOrderAmount(BigDecimal.ZERO);
        v.setActive(true);
        v.setUsedCount(0);
        v.setOwner(testUser);
        return v;
    }

    private void stubApplyVoucher(Voucher v) {
        when(userRepository.findByFirebaseUid("test_firebase_uid_123")).thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(testBooking));
        when(voucherRedemptionRepository.existsByBooking_Id(bookingId)).thenReturn(false);
        when(voucherRepository.findByCodeIgnoreCase(v.getCode())).thenReturn(Optional.of(v));
    }

    @Test
    void applyVoucher_FullPayment_RecalculatesAmountToPay() {
        testBooking.setPaymentOption("FULL_PAYMENT");
        testBooking.setTotalAmount(new BigDecimal("100000.00"));
        testBooking.setDepositAmount(new BigDecimal("100000.00"));
        Voucher v = percentVoucher("P10", "10");
        stubApplyVoucher(v);

        BookingApplyVoucherRequest req = new BookingApplyVoucherRequest();
        req.setVoucherCode("P10");
        bookingService.applyVoucher("test_firebase_uid_123", bookingId, req);

        assertEquals(0, new BigDecimal("90000").compareTo(testBooking.getTotalAmount()));
        assertEquals(0, new BigDecimal("90000").compareTo(testBooking.getDepositAmount()),
                "Trả full: số tiền phải chuyển = tổng sau giảm");
    }

    @Test
    void applyVoucher_Deposit_RecalculatesDeposit30Percent() {
        testBooking.setPaymentOption("DEPOSIT");
        testBooking.setTotalAmount(new BigDecimal("200000.00"));
        testBooking.setDepositAmount(new BigDecimal("60000.00"));
        Voucher v = percentVoucher("P10", "10");
        stubApplyVoucher(v);

        BookingApplyVoucherRequest req = new BookingApplyVoucherRequest();
        req.setVoucherCode("P10");
        bookingService.applyVoucher("test_firebase_uid_123", bookingId, req);

        assertEquals(0, new BigDecimal("180000").compareTo(testBooking.getTotalAmount()));
        assertEquals(0, new BigDecimal("54000").compareTo(testBooking.getDepositAmount()),
                "Đặt cọc: cọc = 30% tổng sau giảm");
    }

    @Test
    void applyVoucher_LegacyBookingWithoutPaymentOption_InfersFromAmounts() {
        testBooking.setPaymentOption(null);                       // đơn tạo trước khi có cột payment_option
        testBooking.setTotalAmount(new BigDecimal("100000.00"));
        testBooking.setDepositAmount(new BigDecimal("100000.00")); // cọc == tổng → trả full
        Voucher v = percentVoucher("P10", "10");
        stubApplyVoucher(v);

        BookingApplyVoucherRequest req = new BookingApplyVoucherRequest();
        req.setVoucherCode("P10");
        bookingService.applyVoucher("test_firebase_uid_123", bookingId, req);

        assertEquals(0, new BigDecimal("90000").compareTo(testBooking.getDepositAmount()));
    }

    @Test
    void removeVoucher_RestoresAmountToPay() {
        testBooking.setPaymentOption("DEPOSIT");
        testBooking.setTotalAmount(new BigDecimal("180000.00"));
        testBooking.setDepositAmount(new BigDecimal("54000.00"));
        testBooking.setDiscountAmount(new BigDecimal("20000.00"));
        Voucher v = percentVoucher("P10", "10");
        v.setUsedCount(1);
        VoucherRedemption redemption = new VoucherRedemption();
        redemption.setVoucher(v);
        redemption.setDiscountValue(new BigDecimal("20000.00"));

        when(userRepository.findByFirebaseUid("test_firebase_uid_123")).thenReturn(Optional.of(testUser));
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(testBooking));
        when(voucherRedemptionRepository.findByBooking_Id(bookingId)).thenReturn(Optional.of(redemption));

        bookingService.removeVoucher("test_firebase_uid_123", bookingId);

        assertEquals(0, new BigDecimal("200000").compareTo(testBooking.getTotalAmount()));
        assertEquals(0, new BigDecimal("60000").compareTo(testBooking.getDepositAmount()));
        assertEquals(0, v.getUsedCount());
    }

    @Test
    void createBooking_StoresPaymentOption_AndLocksCourt() {
        BookingCreateRequest request = new BookingCreateRequest();
        request.setCourtId(testCourt.getId());
        request.setStartTime(LocalDateTime.now().plusHours(2));
        request.setEndTime(LocalDateTime.now().plusHours(3));
        request.setPaymentOption("FULL_PAYMENT");

        when(userRepository.findByFirebaseUid("test_firebase_uid_123")).thenReturn(Optional.of(testUser));
        when(courtRepository.findByIdForUpdate(testCourt.getId())).thenReturn(Optional.of(testCourt));
        when(bookingRepository.countOverlappingBookings(any(), any(), any())).thenReturn(0L);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingCreateResponse res = bookingService.createBooking("test_firebase_uid_123", request);

        verify(courtRepository).findByIdForUpdate(testCourt.getId());     // court bị khóa khi tạo đơn
        verify(courtRepository, never()).findById(any());
        assertEquals(0, res.getTotalAmount().compareTo(res.getDepositAmount()), "Trả full: phải trả = tổng");
    }

    // ===== Bug #4: doanh thu phải gồm cả đơn đã đánh giá (REVIEWED) =====
    @Test
    @SuppressWarnings("unchecked")
    void getRevenueStats_IncludesReviewedBookings() {
        Booking reviewed = new Booking();
        reviewed.setStartTime(LocalDateTime.of(2026, 12, 1, 18, 0));
        reviewed.setTotalAmount(new BigDecimal("150000.00"));
        reviewed.setStatus(BookingStatus.REVIEWED);

        when(userRepository.findByFirebaseUid("test_firebase_uid_123")).thenReturn(Optional.of(testUser));
        when(bookingRepository.findByOwnerWithFilter(eq(testUser.getId()), isNull(), anyList(), isNull(), isNull()))
                .thenReturn(List.of(reviewed));

        List<Map<String, Object>> stats = bookingService.getRevenueStats("test_firebase_uid_123", null, null);

        org.mockito.ArgumentCaptor<List<BookingStatus>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(bookingRepository).findByOwnerWithFilter(eq(testUser.getId()), isNull(), captor.capture(), isNull(), isNull());
        assertTrue(captor.getValue().containsAll(List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED, BookingStatus.REVIEWED)));
        assertEquals(1, stats.size());
        assertEquals(0, new BigDecimal("150000").compareTo((BigDecimal) stats.get(0).get("value")));
    }

    // ===== Bug #5 / #6: chặn đặt ở venue chưa duyệt và ngoài giờ mở cửa =====

    private BookingCreateRequest requestAt(LocalDateTime start, LocalDateTime end) {
        BookingCreateRequest r = new BookingCreateRequest();
        r.setCourtId(testCourt.getId());
        r.setStartTime(start);
        r.setEndTime(end);
        r.setPaymentOption("DEPOSIT");
        return r;
    }

    private void stubCreateUpToLock() {
        when(userRepository.findByFirebaseUid("test_firebase_uid_123")).thenReturn(Optional.of(testUser));
        when(courtRepository.findByIdForUpdate(testCourt.getId())).thenReturn(Optional.of(testCourt));
    }

    @Test
    void createBooking_VenueNotApproved_Rejected() {
        testVenue.setIsActive(false);
        stubCreateUpToLock();
        LocalDateTime d = LocalDate.now().plusDays(2).atTime(9, 0);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> bookingService.createBooking("test_firebase_uid_123", requestAt(d, d.plusHours(1))));
        assertTrue(ex.getMessage().contains("chưa được duyệt"));
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBooking_OutsideOpeningHours_Rejected() {
        testVenue.setOpenTime(java.time.LocalTime.of(5, 0));
        testVenue.setCloseTime(java.time.LocalTime.of(23, 0));
        stubCreateUpToLock();
        LocalDate day = LocalDate.now().plusDays(2);

        // 02:00-03:00: trước giờ mở cửa
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(2, 0), day.atTime(3, 0))));
        // 22:30-23:30: vượt giờ đóng cửa
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(22, 30), day.atTime(23, 30))));
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBooking_InsideOpeningHours_EdgesAllowed() {
        testVenue.setOpenTime(java.time.LocalTime.of(5, 0));
        testVenue.setCloseTime(java.time.LocalTime.of(23, 0));
        stubCreateUpToLock();
        when(bookingRepository.countOverlappingBookings(any(), any(), any())).thenReturn(0L);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        LocalDate day = LocalDate.now().plusDays(2);

        // đúng 05:00 mở cửa và kết thúc đúng 23:00 đóng cửa → hợp lệ
        assertNotNull(bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(5, 0), day.atTime(6, 0))));
        assertNotNull(bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(22, 0), day.atTime(23, 0))));
    }

    @Test
    void createBooking_OvernightVenue_AllowsAfterMidnight() {
        testVenue.setOpenTime(java.time.LocalTime.of(18, 0));   // mở 18:00 → 02:00 hôm sau
        testVenue.setCloseTime(java.time.LocalTime.of(2, 0));
        stubCreateUpToLock();
        when(bookingRepository.countOverlappingBookings(any(), any(), any())).thenReturn(0L);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        LocalDate day = LocalDate.now().plusDays(2);

        assertNotNull(bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(1, 0), day.atTime(2, 0))));
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.createBooking("test_firebase_uid_123", requestAt(day.atTime(3, 0), day.atTime(4, 0))));
    }

    // ===== Bug #7: lịch trống phải hiển thị giá giờ vàng như lúc tính tiền =====
    @Test
    void getAvailability_ShowsPeakPrice_AndFollowsOpeningHours() {
        testVenue.setOpenTime(java.time.LocalTime.of(6, 0));
        testVenue.setCloseTime(java.time.LocalTime.of(22, 0));
        testVenue.setPricingConfig(List.of(new PricingRule(java.time.LocalTime.of(17, 0), java.time.LocalTime.of(22, 0), new BigDecimal("300000"))));
        when(courtRepository.findById(testCourt.getId())).thenReturn(Optional.of(testCourt));
        when(bookingRepository.findByCourtAndDateRange(eq(testCourt.getId()), any(), any())).thenReturn(Collections.emptyList());

        List<TimeSlotResponse> slots = bookingService.getAvailability(testCourt.getId(), LocalDate.now().plusDays(2));

        assertEquals(32, slots.size(), "06:00-22:00 = 32 ô 30 phút");
        assertEquals("06:00", slots.get(0).getTime());
        assertEquals("22:00", slots.get(slots.size() - 1).getEndTime());
        BigDecimal p1630 = slots.stream().filter(s -> s.getTime().equals("16:30")).findFirst().orElseThrow().getPrice();
        BigDecimal p1700 = slots.stream().filter(s -> s.getTime().equals("17:00")).findFirst().orElseThrow().getPrice();
        assertEquals(0, new BigDecimal("100000").compareTo(p1630), "giờ thường: 200k/h → 100k/ô");
        assertEquals(0, new BigDecimal("150000").compareTo(p1700), "giờ vàng: 300k/h → 150k/ô");
    }

    // ===== Bug #8: voucher giới hạn venue =====
    @Test
    void applyVoucher_RestrictedToOtherVenue_NotApplicable() {
        Venue other = new Venue();
        other.setId(UUID.randomUUID());
        Voucher v = percentVoucher("VA", "10");
        v.setVenues(new ArrayList<>(List.of(other)));
        stubApplyVoucher(v);
        BigDecimal before = testBooking.getTotalAmount();

        BookingApplyVoucherRequest req = new BookingApplyVoucherRequest();
        req.setVoucherCode("VA");
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> bookingService.applyVoucher("test_firebase_uid_123", bookingId, req));
        assertEquals("VOUCHER_NOT_APPLICABLE", ex.getMessage());
        assertEquals(0, before.compareTo(testBooking.getTotalAmount()));
        verify(voucherRedemptionRepository, never()).save(any());
    }

    @Test
    void applyVoucher_RestrictedToThisVenue_Applies() {
        Voucher v = percentVoucher("VA", "10");
        v.setVenues(new ArrayList<>(List.of(testVenue)));
        stubApplyVoucher(v);

        BookingApplyVoucherRequest req = new BookingApplyVoucherRequest();
        req.setVoucherCode("VA");
        bookingService.applyVoucher("test_firebase_uid_123", bookingId, req);

        assertEquals(0, new BigDecimal("180000").compareTo(testBooking.getTotalAmount()));
    }
}