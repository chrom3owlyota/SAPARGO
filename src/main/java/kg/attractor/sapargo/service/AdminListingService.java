package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminListingResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.ListingType;

import java.util.UUID;

public interface AdminListingService {
    PageResponse<AdminListingResponse> search(ListingType type, UUID authorId, String status, Boolean removed,
                                              String query, int page, int size);

    AdminListingResponse findById(ListingType type, UUID id);

    AdminListingResponse remove(ListingType type, UUID id, ReasonRequest request);
}
