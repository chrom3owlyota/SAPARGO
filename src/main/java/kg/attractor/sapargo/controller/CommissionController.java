package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.CommissionService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/commissions")
public class CommissionController {
    private final CommissionService commissions;

    public CommissionController(CommissionService commissions) {
        this.commissions = commissions;
    }

    @GetMapping
    public List<CommissionSettingResponse> list() {
        return commissions.listSettings();
    }

    @PutMapping
    public CommissionSettingResponse upsert(@RequestBody CommissionSettingRequest request) {
        return commissions.upsert(request);
    }

    @GetMapping("/calculate")
    public CommissionCalculationResponse calculate(@RequestParam OrderType serviceType,
                                                    @RequestParam(required = false) VehicleType vehicleType,
                                                    @RequestParam BigDecimal amount) {
        return commissions.calculate(serviceType, vehicleType, amount);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void delete(@PathVariable java.util.UUID id) {
        commissions.delete(id);
    }
}
