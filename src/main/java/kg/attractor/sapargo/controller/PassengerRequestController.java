package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.PassengerRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PassengerRequestController {
    private final PassengerRequestService service;
    public PassengerRequestController(PassengerRequestService service) { this.service = service; }
    @PostMapping("/trips/{tripId}/passenger-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public PassengerRequestResponse create(@PathVariable UUID tripId) { return service.create(tripId); }
    @GetMapping("/trips/{tripId}/passenger-requests")
    public PageResponse<PassengerRequestResponse> byTrip(@PathVariable UUID tripId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.findByTrip(tripId, page, size);
    }
    @GetMapping("/my/passenger-requests")
    public PageResponse<PassengerRequestResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.findMine(MyScope.parse(scope), page, size);
    }
    @GetMapping("/passenger-requests/{id}")
    public PassengerRequestResponse get(@PathVariable UUID id) { return service.findById(id); }
    @PostMapping("/passenger-requests/{id}/confirm")
    public PassengerRequestResponse confirm(@PathVariable UUID id) { return service.confirm(id); }
    @PostMapping("/passenger-requests/{id}/reject")
    public PassengerRequestResponse reject(@PathVariable UUID id) { return service.reject(id); }
    @PostMapping("/passenger-requests/{id}/cancel")
    public PassengerRequestResponse cancel(@PathVariable UUID id) { return service.cancel(id); }
    @GetMapping("/passenger-requests/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) { return service.getContacts(id); }
}
