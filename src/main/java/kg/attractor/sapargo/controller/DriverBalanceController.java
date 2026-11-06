package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/balance")
public class DriverBalanceController {
    private final DriverBalanceService balances;
    private final UserService users;

    public DriverBalanceController(DriverBalanceService balances, UserService users) {
        this.balances = balances;
        this.users = users;
    }

    @GetMapping
    public DriverBalanceResponse current() {
        return balances.current(users.getCurrentUser());
    }

    @GetMapping("/operations")
    public PageResponse<BalanceOperationResponse> history(@RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return balances.history(users.getCurrentUser(), page, size);
    }

    @GetMapping("/operations/{id}")
    public BalanceOperationResponse operation(@PathVariable UUID id) {
        return balances.operation(users.getCurrentUser(), id);
    }
}
