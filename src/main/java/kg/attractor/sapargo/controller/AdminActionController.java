package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.service.AdminActionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminActionController {
    private final AdminActionService actions;

    public AdminActionController(AdminActionService actions) {
        this.actions = actions;
    }

    @GetMapping("/api/admin/actions")
    public PageResponse<AdminActionResponse> search(
            @RequestParam(required = false) UUID adminId,
            @RequestParam(required = false) AdminActionType action,
            @RequestParam(required = false) AdminTargetType targetType,
            @RequestParam(required = false) String targetKind,
            @RequestParam(required = false) UUID targetId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return actions.search(adminId, action, targetType, targetKind, targetId, userId, page, size);
    }
}
