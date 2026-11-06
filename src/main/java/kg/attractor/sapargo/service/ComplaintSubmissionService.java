package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.ComplaintRequest;
import kg.attractor.sapargo.dto.ComplaintResponse;
import kg.attractor.sapargo.models.enums.PhotoOwnerType;
import kg.attractor.sapargo.service.impl.ComplaintService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Service
public class ComplaintSubmissionService {
    private final ComplaintService complaints;
    private final PhotoService photos;

    public ComplaintSubmissionService(ComplaintService complaints, PhotoService photos) {
        this.complaints = complaints;
        this.photos = photos;
    }

    @Transactional
    public ComplaintResponse submit(ComplaintRequest request, List<MultipartFile> files) {
        var complaint = complaints.create(request);
        if (files != null && !files.isEmpty()) photos.upload(PhotoOwnerType.COMPLAINT, complaint.id(), files);
        return complaint;
    }
}
