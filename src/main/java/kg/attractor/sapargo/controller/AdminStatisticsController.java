package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.repository.AdminStatisticsRepository;
import kg.attractor.sapargo.service.StatisticsPeriod;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.Map;

@Tag(name = "Администрирование · Статистика")
@RestController
public class AdminStatisticsController {
    private final AdminStatisticsRepository statistics;
    public AdminStatisticsController(AdminStatisticsRepository statistics) { this.statistics=statistics; }
    @Operation(summary = "Получить показатели и динамику за период",
            description = "Только ADMIN. Показатели, ряды по дням и распределение заказов относятся к одному периоду по времени Бишкека. Для custom передайте обе даты.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/admin/statistics")
    public Map<String,Object> get(@RequestParam(defaultValue="30d") String period,
            @RequestParam(required=false) LocalDate start, @RequestParam(required=false) LocalDate end) {
        return statistics.read(StatisticsPeriod.resolve(period,start,end,Clock.systemUTC()));
    }
}
