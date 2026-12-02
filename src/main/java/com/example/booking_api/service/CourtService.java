package com.example.booking_api.service;

import com.example.booking_api.dto.court.CourtRequest;
import com.example.booking_api.dto.court.CourtResponse;
import com.example.booking_api.entity.Court;
import com.example.booking_api.entity.User;
import com.example.booking_api.entity.Venue;
import com.example.booking_api.entity.enums.UserRole;
import com.example.booking_api.repository.CourtRepository;
import com.example.booking_api.repository.UserRepository;
import com.example.booking_api.repository.VenueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CourtService {

    private final CourtRepository courtRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;

    // ---------------- CREATE ----------------
    public CourtResponse createCourt(String firebaseUid, UUID venueId, CourtRequest req) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue not found"));
        assertCanManage(firebaseUid, venue);

        Court court = new Court();
        court.setVenue(venue);
        court.setName(req.getName());
        court.setSport(req.getSport());
        court.setPricePerHour(req.getPricePerHour());
        court.setImageUrl(req.getImageUrl());
        court.setIsActive(req.getIsActive());

        courtRepository.save(court);
        return mapToResponse(court);
    }

    // ---------------- LIST ----------------
    public List<CourtResponse> getCourts(UUID venueId) {
        return courtRepository.findByVenueId(venueId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    // ---------------- DETAIL ----------------
    public CourtResponse getCourtById(UUID venueId, UUID courtId) {
        return mapToResponse(findCourtInVenue(venueId, courtId));
    }

    // ---------------- UPDATE ----------------
    public CourtResponse updateCourt(String firebaseUid, UUID venueId, UUID courtId, CourtRequest req) {
        Court court = findCourtInVenue(venueId, courtId);
        assertCanManage(firebaseUid, court.getVenue());

        court.setName(req.getName());
        court.setSport(req.getSport());
        court.setPricePerHour(req.getPricePerHour());
        court.setIsActive(req.getIsActive());

        courtRepository.save(court);
        return mapToResponse(court);
    }

    // ---------------- DELETE ----------------
    public void deleteCourt(String firebaseUid, UUID venueId, UUID courtId) {
        Court court = findCourtInVenue(venueId, courtId);
        assertCanManage(firebaseUid, court.getVenue());

        courtRepository.delete(court);
    }

    // ---------------- HELPERS ----------------
    private Court findCourtInVenue(UUID venueId, UUID courtId) {
        Court court = courtRepository.findById(courtId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Court not found"));
        if (!court.getVenue().getId().equals(venueId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Court does not belong to this venue");
        }
        return court;
    }

    /** Chỉ chủ của venue (hoặc ADMIN) được thêm / sửa / xóa court của venue đó. */
    private void assertCanManage(String firebaseUid, Venue venue) {
        User me = userRepository.findByFirebaseUid(firebaseUid)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        boolean isAdmin = me.getRole() == UserRole.ADMIN;
        boolean isOwner = venue.getOwner() != null && venue.getOwner().getId().equals(me.getId());
        if (!isAdmin && !isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not the owner of this venue");
        }
    }

    // ---------------- MAPPING ----------------
    private CourtResponse mapToResponse(Court c) {
        CourtResponse res = new CourtResponse();
        res.setId(c.getId());
        res.setVenueId(c.getVenue().getId());
        res.setName(c.getName());
        res.setSport(c.getSport());
        res.setPricePerHour(c.getPricePerHour());
        res.setImageUrl(c.getImageUrl());
        res.setIsActive(c.getIsActive());
        return res;
    }
}
