package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.FreeTransportRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class FreeTransportRequestController {
    private final FreeTransportRequestService requests;

    public FreeTransportRequestController(FreeTransportRequestService requests) {
        this.requests = requests;
    }

    @PostMapping("/api/free-transports/{id}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public FreeTransportRequestResponse create(@PathVariable UUID id,
            @Valid @RequestBody FreeTransportRequestCreateRequest request) {
        return requests.create(id, request);
    }

    @GetMapping("/api/free-transports/{id}/requests")
    public PageResponse<FreeTransportRequestResponse> forTransport(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return requests.findByTransport(id, page, size);
    }

    @GetMapping("/api/my/free-transport-requests")
    public PageResponse<FreeTransportRequestResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(required = false) UUID freeTransportId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return requests.findMine(MyScope.parse(scope), freeTransportId, page, size);
    }

    @PostMapping("/api/free-transport-requests/{id}/accept")
    public FreeTransportRequestResponse accept(@PathVariable UUID id) {
        return requests.accept(id);
    }

    @PostMapping("/api/free-transport-requests/{id}/reject")
    public FreeTransportRequestResponse reject(@PathVariable UUID id) {
        return requests.reject(id);
    }

    @PostMapping("/api/free-transport-requests/{id}/cancel")
    public FreeTransportRequestResponse cancel(@PathVariable UUID id) {
        return requests.cancel(id);
    }

    @PostMapping("/api/free-transport-requests/{id}/complete")
    public FreeTransportRequestResponse complete(@PathVariable UUID id,
            @Valid @RequestBody(required = false) CompleteTransportRequest body) {
        return body == null ? requests.complete(id) : requests.complete(id, body.totalPrice());
    }

    @GetMapping("/api/free-transport-requests/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) {
        return requests.getContacts(id);
    }
}
