package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalCountRequest;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.dto.CargoRequestResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.TelegramContactRequest;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoSort;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Перевозка животных")
@RestController
public class AnimalRequestController {
    private final PublicationService publications;

    private final CargoRequestService cargo;

    public AnimalRequestController(PublicationService publications, CargoRequestService cargo) {
        this.cargo = cargo;
        this.publications = publications;
    }

    @Operation(summary = "Опубликовать заявку на перевозку животных",
            description = "Клиент с телефоном. создание заявки.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/api/animal-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public CargoRequestResponse create(@Valid @RequestBody AnimalRequestCreateRequest request) {
        return publications.createAnimalRequest(request);
    }

    @Operation(summary = "Изменить заявку на перевозку животных",
            description = "Только автор. Тело как при публикации, получатель меняется отдельным запросом. Доступно, пока водитель не выбран.")
    @ApiResponse(responseCode = "200", description = "Обновлённая заявка", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked - исполнитель уже выбран или есть подтверждённые участники; publication_closed - объявление завершено, отменено или истекло")
    @PutMapping("/api/animal-requests/{id}")
    public CargoRequestResponse update(@PathVariable UUID id, @Valid @RequestBody AnimalRequestCreateRequest request) {
        return publications.updateAnimalRequest(id, request);
    }

    @Operation(summary = "Изменить количество животных",
            description = "Отправитель может изменить число животных до закрытия публикации. Постороннему пользователю возвращается 404.")
    @ApiResponse(responseCode = "204", description = "Операция выполнена, тело ответа отсутствует")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (publication_closed)")
    @PatchMapping("/api/animal-requests/{id}/count")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateCount(@PathVariable UUID id, @Valid @RequestBody AnimalCountRequest request) {
        cargo.updateAnimalCount(id, request.animalCount().intValueExact());
    }

    @Operation(summary = "Получить контакт Telegram по заявке на перевозку животных",
            description = "Приватный контакт своей заявки для формы редактирования. Постороннему пользователю или заявке без Telegram возвращается 404.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/animal-requests/{id}/telegram-contact")
    public TelegramContactRequest telegram(@PathVariable UUID id) {
        return new TelegramContactRequest(cargo.getTelegramContact(id, CargoRequestKind.ANIMALS));
    }

    @Operation(summary = "Найти заявки на перевозку животных",
            description = "Публичный поиск с необязательными `fromLocalityKey`, `toLocalityKey`, `date=YYYY-MM-DD`, `vehicleType`, `serviceCategory`, `maxPrice`, `sort` (DEPARTURE, PUBLISHED, PRICE_ASC, PRICE_DESC), `page`, `size`. фильтры действуют совместно.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/animal-requests")
    public PageResponse<CargoRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) CargoSort sort,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String serviceCategory,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        vehicleType = SearchFilterValues.code(vehicleType);
        serviceCategory = SearchFilterValues.code(serviceCategory);
        if (serviceCategory != null) return publications.searchAnimals(fromLocalityKey, toLocalityKey, date, vehicleType,
                sort, maxPrice == null ? null : SearchFilterValues.maxPrice(maxPrice), serviceCategory, page, size);
        if (maxPrice == null) return publications.searchAnimals(fromLocalityKey, toLocalityKey, date, vehicleType, sort, page, size);
        return publications.searchAnimals(fromLocalityKey, toLocalityKey, date, vehicleType, sort, SearchFilterValues.maxPrice(maxPrice), page, size);
    }

    @Operation(summary = "Получить карточку перевозки животных",
            description = "Публичные подробности заявки типа ANIMALS. другой тип возвращает 404.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/animal-requests/{id}")
    public CargoRequestResponse findById(@PathVariable UUID id) {
        return publications.getAnimalRequest(id);
    }

    @Operation(summary = "Посмотреть свои заявки на перевозку животных",
            description = "Авторизованный пользователь. свои заявки на животных.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/my/animal-requests")
    public PageResponse<CargoRequestResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return publications.myAnimals(page, size);
    }

    @Operation(summary = "Отменить перевозку животных",
            description = "Автор или выбранный водитель. правила отмены такие же, как у `/api/cargo-requests/{id}/cancel`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/animal-requests/{id}/cancel")
    public CargoRequestResponse cancel(@PathVariable UUID id) {
        CargoRequestResponse request = publications.getAnimalRequest(id);
        return publications.finishCargo(request.id(), false);
    }

    @Operation(summary = "Завершить перевозку животных",
            description = "Только выбранный водитель. правила завершения такие же, как у грузовой заявки.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/animal-requests/{id}/complete")
    public CargoRequestResponse complete(@PathVariable UUID id) {
        CargoRequestResponse request = publications.getAnimalRequest(id);
        return publications.finishCargo(request.id(), true);
    }
}