package com.example.booking_api.service;

import com.example.booking_api.entity.Court;
import com.example.booking_api.entity.User;
import com.example.booking_api.entity.Venue;
import com.example.booking_api.entity.Voucher;
import com.example.booking_api.entity.enums.UserRole;
import com.example.booking_api.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Bug #9: xóa / từ chối venue có court không được lỗi khóa ngoại; venue có booking bị chặn có kiểm soát. */
@ExtendWith(MockitoExtension.class)
class VenueServiceDeleteTest {

    @Mock private VenueRepository venueRepository;
    @Mock private UserRepository userRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private CourtRepository courtRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private VoucherRepository voucherRepository;
    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @InjectMocks private VenueService venueService;

    private User owner;
    private Venue venue;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setId(UUID.randomUUID());
        owner.setFirebaseUid("owner");
        owner.setRole(UserRole.OWNER);

        venue = new Venue();
        venue.setId(UUID.randomUUID());
        venue.setOwner(owner);
    }

    @Test
    void deleteVenue_WithBookings_BlockedAndNothingDeleted() {
        when(userRepository.findByFirebaseUid("owner")).thenReturn(Optional.of(owner));
        when(venueRepository.findById(venue.getId())).thenReturn(Optional.of(venue));
        when(bookingRepository.existsByCourt_Venue_Id(venue.getId())).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> venueService.deleteVenue("owner", venue.getId()));
        assertEquals("VENUE_HAS_BOOKINGS", ex.getMessage());
        verify(courtRepository, never()).deleteAll(any());
        verify(venueRepository, never()).delete(any());
    }

    @Test
    void deleteVenue_WithCourtsAndVoucherLink_DeletesChildrenBeforeVenue() {
        Court c1 = new Court();
        c1.setId(UUID.randomUUID());
        Venue otherVenue = new Venue();
        otherVenue.setId(UUID.randomUUID());
        Voucher voucher = new Voucher();
        voucher.setVenues(new ArrayList<>(List.of(venue, otherVenue)));

        when(userRepository.findByFirebaseUid("owner")).thenReturn(Optional.of(owner));
        when(venueRepository.findById(venue.getId())).thenReturn(Optional.of(venue));
        when(bookingRepository.existsByCourt_Venue_Id(venue.getId())).thenReturn(false);
        when(voucherRepository.findAllByVenues_Id(venue.getId())).thenReturn(List.of(voucher));
        when(courtRepository.findByVenueId(venue.getId())).thenReturn(List.of(c1));

        venueService.deleteVenue("owner", venue.getId());

        assertEquals(List.of(otherVenue), voucher.getVenues(), "chỉ gỡ liên kết với venue bị xóa");
        InOrder order = inOrder(voucherRepository, courtRepository, venueRepository);
        order.verify(voucherRepository).save(voucher);
        order.verify(courtRepository).deleteAll(List.of(c1));
        order.verify(venueRepository).delete(venue);
    }

    @Test
    void deleteVenue_ByOtherOwner_Forbidden() {
        User other = new User();
        other.setId(UUID.randomUUID());
        other.setRole(UserRole.OWNER);
        when(userRepository.findByFirebaseUid("other")).thenReturn(Optional.of(other));
        when(venueRepository.findById(venue.getId())).thenReturn(Optional.of(venue));

        assertThrows(SecurityException.class, () -> venueService.deleteVenue("other", venue.getId()));
        verify(venueRepository, never()).delete(any());
    }
}
