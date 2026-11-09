package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.repository.AdminStatisticsRepository;
import kg.attractor.sapargo.service.StatisticsPeriod;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.Map;

@RestController
public class AdminStatisticsController {
    private final AdminStatisticsRepository statistics;
    public AdminStatisticsController(AdminStatisticsRepository statistics) { this.statistics=statistics; }
    @GetMapping("/api/admin/statistics")
    public Map<String,Object> get(@RequestParam(defaultValue="30d") String period,
            @RequestParam(required=false) LocalDate start, @RequestParam(required=false) LocalDate end) {
        return statistics.read(StatisticsPeriod.resolve(period,start,end,Clock.systemUTC()));
    }
}
