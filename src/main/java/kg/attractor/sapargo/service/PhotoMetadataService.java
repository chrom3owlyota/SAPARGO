package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PhotoResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.PhotoOwnerType;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.impl.ComplaintService;
import kg.attractor.sapargo.storage.PhotoStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PhotoMetadataService {
    public static final int MAX_OBJECT_PHOTOS = 6;

    private final PhotoRepository photos;
    private final UserRepository users;
    private final VehicleRepository vehicles;
    private final CargoRequestRepository cargoRequests;
    private final ParcelOrderRepository parcelOrders;
    private final ParcelRequestRepository parcelRequests;
    private final ComplaintService complaints;
    private final PhotoStorageService storage;

    public PhotoMetadataService(PhotoRepository photos, UserRepository users, VehicleRepository vehicles,
                                CargoRequestRepository cargoRequests, ParcelOrderRepository parcelOrders,
                                ParcelRequestRepository parcelRequests, PhotoStorageService storage, ComplaintService complaints) {
        this.photos = photos;
        this.users = users;
        this.vehicles = vehicles;
        this.cargoRequests = cargoRequests;
        this.parcelOrders = parcelOrders;
        this.parcelRequests = parcelRequests;
        this.storage = storage;
        this.complaints = complaints;
    }


    @Transactional
    public SaveResult saveAll(PhotoOwnerType type, UUID ownerId, UUID actorId,
                              List<PhotoStorageService.StoredPhoto> newFiles) {
        if (newFiles == null || newFiles.isEmpty()) throw bad("photo_required");
        if (type == PhotoOwnerType.PROFILE && newFiles.size() != 1) throw bad("photo_limit_reached");

        Owner owner = lockAndAuthorize(type, ownerId, actorId);
        List<String> removedKeys = new ArrayList<>();
        if (type == PhotoOwnerType.PROFILE) {
            List<Photo> old = photos.findByProfileOwner_Id(owner.id());
            removedKeys.addAll(old.stream().map(Photo::getStorageKey).toList());
            photos.deleteAll(old);
            photos.flush();
        } else if (count(owner) + newFiles.size() > MAX_OBJECT_PHOTOS) {
            throw new ApiException(HttpStatus.CONFLICT, "photo_limit_reached");
        }

        List<Photo> saved = new ArrayList<>();
        for (PhotoStorageService.StoredPhoto file : newFiles) {
            Photo photo = new Photo();
            applyOwner(photo, type, owner);
            photo.setStorageKey(file.storageKey());
            photo.setContentType(file.contentType());
            photo.setSizeBytes(file.sizeBytes());
            saved.add(photos.save(photo));
        }
        photos.flush();
        return new SaveResult(saved.stream().map(PhotoMetadataService::toResponse).toList(), removedKeys);
    }

    @Transactional
    public ReplaceResult replace(UUID photoId, UUID actorId, PhotoStorageService.StoredPhoto newFile) {
        Photo initial = photos.findById(photoId).orElseThrow(() -> notFound());
        PhotoOwnerType type = ownerType(initial);
        UUID ownerId = ownerId(initial, type);
        lockAndAuthorize(type, ownerId, actorId);
        Photo photo = photos.findByIdForUpdate(photoId).orElseThrow(() -> notFound());
        if (ownerType(photo) != type || !ownerId(photo, type).equals(ownerId)) throw notFound();
        String oldKey = photo.getStorageKey();
        photo.setStorageKey(newFile.storageKey());
        photo.setContentType(newFile.contentType());
        photo.setSizeBytes(newFile.sizeBytes());
        photos.flush();
        return new ReplaceResult(toResponse(photo), oldKey);
    }

    @Transactional
    public String delete(UUID photoId, UUID actorId) {
        Photo initial = photos.findById(photoId).orElseThrow(() -> notFound());
        PhotoOwnerType type = ownerType(initial);
        UUID ownerId = ownerId(initial, type);
        lockAndAuthorize(type, ownerId, actorId);
        Photo photo = photos.findByIdForUpdate(photoId).orElseThrow(() -> notFound());
        String key = photo.getStorageKey();
        String quarantineName = storage.quarantineForDelete(key);
        if (quarantineName != null) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_COMMITTED) storage.finalizeQuarantinedDelete(quarantineName);
                    else storage.restoreQuarantinedDelete(key, quarantineName);
                }
            });
        }
        photos.delete(photo);
        photos.flush();
        return key;
    }

    @Transactional(readOnly = true)
    public List<PhotoResponse> list(PhotoOwnerType type, UUID ownerId, UUID actorId) {
        if (ownerId == null) throw bad("owner_required");
        assertOwnerExistsAndReadable(type, ownerId, actorId);
        return photosFor(type, ownerId).stream().map(PhotoMetadataService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public PhotoAccess getReadablePhoto(UUID photoId, UUID actorId) {
        Photo photo = photos.findById(photoId).orElseThrow(() -> notFound());
        PhotoOwnerType type = ownerType(photo);
        assertOwnerExistsAndReadable(type, ownerId(photo, type), actorId);
        return new PhotoAccess(photo.getStorageKey(), photo.getContentType(), photo.getSizeBytes());
    }

    @Transactional(readOnly = true)
    public List<String> allStorageKeys() {
        return photos.findAll().stream().map(Photo::getStorageKey).toList();
    }

    private Owner lockAndAuthorize(PhotoOwnerType type, UUID ownerId, UUID actorId) {
        if (actorId == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "authentication_required");
        return switch (type) {
            case COMPLAINT -> {
                Complaint complaint = complaints.lockForPhotos(requireOwnerId(ownerId), actorId);
                yield new Owner(null, null, null, null, null, complaint, complaint.getId());
            }
            case PROFILE -> {
                UUID targetId = ownerId == null ? actorId : ownerId;
                if (!targetId.equals(actorId)) throw forbidden();
                User user = users.findByIdForUpdate(actorId).orElseThrow(() -> notFound());
                yield new Owner(user, null, null, null, null, null, user.getId());
            }
            case VEHICLE -> {
                Vehicle vehicle = vehicles.findByIdForUpdate(requireOwnerId(ownerId)).orElseThrow(() -> notFound());
                if (!vehicle.getOwner().getId().equals(actorId)) throw forbidden();
                yield new Owner(null, vehicle, null, null, null, null, vehicle.getId());
            }
            case CARGO_REQUEST -> {
                CargoRequest cargo = cargoRequests.findByIdForUpdate(requireOwnerId(ownerId)).orElseThrow(() -> notFound());
                if (!cargo.getClient().getId().equals(actorId)) throw forbidden();
                yield new Owner(null, null, cargo, null, null, null, cargo.getId());
            }
            case PARCEL_ORDER -> {
                ParcelOrder order = parcelOrders.findByIdForUpdate(requireOwnerId(ownerId)).orElseThrow(() -> notFound());
                if (!order.getSender().getId().equals(actorId)) throw forbidden();
                yield new Owner(null, null, null, order, null, null, order.getId());
            }
            case PARCEL_REQUEST -> {
                ParcelRequest request = parcelRequests.findByIdForUpdate(requireOwnerId(ownerId)).orElseThrow(() -> notFound());
                if (!request.getSender().getId().equals(actorId)) throw forbidden();
                yield new Owner(null, null, null, null, request, null, request.getId());
            }
        };
    }

    private void assertOwnerExistsAndReadable(PhotoOwnerType type, UUID ownerId, UUID actorId) {
        switch (type) {
            case COMPLAINT -> complaints.checkPhotoAccess(ownerId, actorId);
            case PROFILE -> {
                if (!users.existsById(ownerId)) throw notFound();
            }
            case VEHICLE -> {
                if (!vehicles.existsById(ownerId)) throw notFound();
            }
            case CARGO_REQUEST -> {
                if (!cargoRequests.existsById(ownerId)) throw notFound();
            }
            case PARCEL_ORDER -> {
                if (!parcelOrders.existsById(ownerId)) throw notFound();
            }
            case PARCEL_REQUEST -> {
                ParcelRequest request = parcelRequests.findById(ownerId).orElseThrow(() -> notFound());
                if (actorId == null || (!request.getSender().getId().equals(actorId)
                        && !request.getTrip().getDriver().getId().equals(actorId))) {
                    throw notFound();
                }
            }
        }
    }

    private long count(Owner owner) {
        if (owner.complaint() != null) return photos.countByComplaint_Id(owner.id());
        if (owner.vehicle() != null) return photos.countByVehicle_Id(owner.id());
        if (owner.cargoRequest() != null) return photos.countByCargoRequest_Id(owner.id());
        if (owner.parcelOrder() != null) return photos.countByParcelOrder_Id(owner.id());
        if (owner.parcelRequest() != null) return photos.countByParcelRequest_Id(owner.id());
        return photos.findByProfileOwner_Id(owner.id()).size();
    }

    private List<Photo> photosFor(PhotoOwnerType type, UUID id) {
        return switch (type) {
            case COMPLAINT -> photos.findByComplaint_IdOrderByCreatedAtAscIdAsc(id);
            case PROFILE -> photos.findByProfileOwner_IdOrderByCreatedAtAscIdAsc(id);
            case VEHICLE -> photos.findByVehicle_IdOrderByCreatedAtAscIdAsc(id);
            case CARGO_REQUEST -> photos.findByCargoRequest_IdOrderByCreatedAtAscIdAsc(id);
            case PARCEL_ORDER -> photos.findByParcelOrder_IdOrderByCreatedAtAscIdAsc(id);
            case PARCEL_REQUEST -> photos.findByParcelRequest_IdOrderByCreatedAtAscIdAsc(id);
        };
    }

    private static void applyOwner(Photo photo, PhotoOwnerType type, Owner owner) {
        switch (type) {
            case COMPLAINT -> photo.setComplaint(owner.complaint());
            case PROFILE -> photo.setProfileOwner(owner.user());
            case VEHICLE -> photo.setVehicle(owner.vehicle());
            case CARGO_REQUEST -> photo.setCargoRequest(owner.cargoRequest());
            case PARCEL_ORDER -> photo.setParcelOrder(owner.parcelOrder());
            case PARCEL_REQUEST -> photo.setParcelRequest(owner.parcelRequest());
        }
    }

    private static PhotoOwnerType ownerType(Photo photo) {
        int count = (photo.getProfileOwner() != null ? 1 : 0) + (photo.getVehicle() != null ? 1 : 0)
                + (photo.getCargoRequest() != null ? 1 : 0) + (photo.getParcelOrder() != null ? 1 : 0)
                + (photo.getParcelRequest() != null ? 1 : 0) + (photo.getComplaint() != null ? 1 : 0);
        if (count != 1) throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "invalid_photo_owner");
        if (photo.getComplaint() != null) return PhotoOwnerType.COMPLAINT;
        if (photo.getProfileOwner() != null) return PhotoOwnerType.PROFILE;
        if (photo.getVehicle() != null) return PhotoOwnerType.VEHICLE;
        if (photo.getCargoRequest() != null) return PhotoOwnerType.CARGO_REQUEST;
        if (photo.getParcelOrder() != null) return PhotoOwnerType.PARCEL_ORDER;
        return PhotoOwnerType.PARCEL_REQUEST;
    }

    private static UUID ownerId(Photo photo, PhotoOwnerType type) {
        return switch (type) {
            case COMPLAINT -> photo.getComplaint().getId();
            case PROFILE -> photo.getProfileOwner().getId();
            case VEHICLE -> photo.getVehicle().getId();
            case CARGO_REQUEST -> photo.getCargoRequest().getId();
            case PARCEL_ORDER -> photo.getParcelOrder().getId();
            case PARCEL_REQUEST -> photo.getParcelRequest().getId();
        };
    }

    private static PhotoResponse toResponse(Photo photo) {
        return PhotoResponse.from(photo.getId(), photo.getContentType(), photo.getSizeBytes(), photo.getCreatedAt());
    }

    private static UUID requireOwnerId(UUID ownerId) {
        if (ownerId == null) throw bad("owner_required");
        return ownerId;
    }

    private static ApiException bad(String code) { return new ApiException(HttpStatus.BAD_REQUEST, code); }
    private static ApiException notFound() { return new ApiException(HttpStatus.NOT_FOUND, "not_found"); }
    private static ApiException forbidden() { return new ApiException(HttpStatus.FORBIDDEN, "forbidden"); }

    private record Owner(User user, Vehicle vehicle, CargoRequest cargoRequest,
                         ParcelOrder parcelOrder, ParcelRequest parcelRequest, Complaint complaint, UUID id) { }
    public record SaveResult(List<PhotoResponse> photos, List<String> removedKeys) { }
    public record ReplaceResult(PhotoResponse photo, String removedKey) { }
    public record PhotoAccess(String storageKey, String contentType, long sizeBytes) { }
}
