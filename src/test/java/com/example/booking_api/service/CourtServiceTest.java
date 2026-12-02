package com.example.booking_api.service;

import com.example.booking_api.dto.court.CourtRequest;
import com.example.booking_api.entity.Court;
import com.example.booking_api.entity.User;
import com.example.booking_api.entity.Venue;
import com.example.booking_api.entity.enums.SportType;
import com.example.booking_api.entity.enums.UserRole;
import com.example.booking_api.repository.CourtRepository;
import com.example.booking_api.repository.UserRepository;
import com.example.booking_api.repository.VenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Bug #1: chỉ chủ venue (hoặc ADMIN) được thêm / sửa / xóa court. */
@ExtendWith(MockitoExtension.class)
class CourtServiceTest {

    @Mock private CourtRepository courtRepository;
    @Mock private VenueRepository venueRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private CourtService courtService;

    private User owner, otherOwner, admin;
    private Venue venue;
    private Court court;
    private CourtRequest req;

    private static User user(String uid, UserRole role) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setFirebaseUid(uid);
        u.setRole(role);
        return u;
    }

    @BeforeEach
    void setUp() {
        owner = user("owner", UserRole.OWNER);
        otherOwner = user("other", UserRole.OWNER);
        admin = user("admin", UserRole.ADMIN);

        venue = new Venue();
        venue.setId(UUID.randomUUID());
        venue.setOwner(owner);

        court = new Court();
        court.setId(UUID.randomUUID());
        court.setVenue(venue);
        court.setPricePerHour(new BigDecimal("100000"));

        req = new CourtRequest();
        req.setName("San 1");
        req.setSport(SportType.BADMINTON);
        req.setPricePerHour(new BigDecimal("1"));
        req.setIsActive(true);
    }

    private static void assertStatus(HttpStatus expected, Executable call) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, call::run);
        assertEquals(expected, ex.getStatusCode());
    }

    @FunctionalInterface
    private interface Executable { void run(); }

    @Test
    void createCourt_ByOwnerOfVenue_Succeeds() {
        when(venueRepository.findById(venue.getId())).thenReturn(Optional.of(venue));
        when(userRepository.findByFirebaseUid("owner")).thenReturn(Optional.of(owner));

        assertNotNull(courtService.createCourt("owner", venue.getId(), req));
        verify(courtRepository).save(any(Court.class));
    }

    @Test
    void createCourt_ByOtherOwner_Forbidden() {
        when(venueRepository.findById(venue.getId())).thenReturn(Optional.of(venue));
        when(userRepository.findByFirebaseUid("other")).thenReturn(Optional.of(otherOwner));

        assertStatus(HttpStatus.FORBIDDEN, () -> courtService.createCourt("other", venue.getId(), req));
        verify(courtRepository, never()).save(any());
    }

    @Test
    void updateCourt_ByOtherOwner_Forbidden_PriceUnchanged() {
        when(courtRepository.findById(court.getId())).thenReturn(Optional.of(court));
        when(userRepository.findByFirebaseUid("other")).thenReturn(Optional.of(otherOwner));

        assertStatus(HttpStatus.FORBIDDEN, () -> courtService.updateCourt("other", venue.getId(), court.getId(), req));
        assertEquals(0, new BigDecimal("100000").compareTo(court.getPricePerHour()));
        verify(courtRepository, never()).save(any());
    }

    @Test
    void deleteCourt_ByOtherOwner_Forbidden() {
        when(courtRepository.findById(court.getId())).thenReturn(Optional.of(court));
        when(userRepository.findByFirebaseUid("other")).thenReturn(Optional.of(otherOwner));

        assertStatus(HttpStatus.FORBIDDEN, () -> courtService.deleteCourt("other", venue.getId(), court.getId()));
        verify(courtRepository, never()).delete(any());
    }

    @Test
    void deleteCourt_ByAdmin_Succeeds() {
        when(courtRepository.findById(court.getId())).thenReturn(Optional.of(court));
        when(userRepository.findByFirebaseUid("admin")).thenReturn(Optional.of(admin));

        courtService.deleteCourt("admin", venue.getId(), court.getId());
        verify(courtRepository).delete(court);
    }

    @Test
    void updateCourt_WrongVenueInUrl_NotFound() {
        when(courtRepository.findById(court.getId())).thenReturn(Optional.of(court));

        assertStatus(HttpStatus.NOT_FOUND, () -> courtService.updateCourt("owner", UUID.randomUUID(), court.getId(), req));
    }
}
