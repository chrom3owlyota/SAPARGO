package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.MyActivityResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.repository.MyActivityRepository;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class MyActivityService {
    private final MyActivityRepository activity;
    private final UserService users;

    public MyActivityService(MyActivityRepository activity, UserService users) {
        this.activity = activity;
        this.users = users;
    }

    public PageResponse<MyActivityResponse> find(String role, String scope, String section, int page, int size) {
        OfferMapper.pageRequest(page, size);
        if (!Set.of("client", "driver").contains(role) || !Set.of("active", "history").contains(scope)
                || !Set.of("orders", "publications").contains(section)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        OffsetDateTime now = OffsetDateTime.now();
        var filter = new MyActivityRepository.Filter(users.getCurrentUser().getId(), role, scope.equals("active"),
                section.equals("publications"), now, now.atZoneSameInstant(OfferMapper.BISHKEK).toLocalDate());
        return new PageResponse<>(activity.find(filter, size, (long) page * size).stream()
                .map(MyActivityMapper::response).toList(), page, size, activity.count(filter));
    }
}
