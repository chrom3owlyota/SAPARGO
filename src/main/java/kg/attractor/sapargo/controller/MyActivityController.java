package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.MyActivityResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.service.impl.MyActivityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MyActivityController {
    private final MyActivityService activity;

    public MyActivityController(MyActivityService activity) {
        this.activity = activity;
    }

    @GetMapping("/api/my/activity")
    public PageResponse<MyActivityResponse> find(@RequestParam(defaultValue = "client") String role,
                                                @RequestParam(defaultValue = "active") String scope,
                                                @RequestParam(defaultValue = "orders") String section,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return activity.find(role, scope, section, page, size);
    }
}
