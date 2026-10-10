package kg.attractor.sapargo.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.*;
import org.springframework.transaction.annotation.Transactional;

public interface AccountService {
    AccountResponse getCurrentAccount();


    @Transactional
    AccountResponse updatePhone(PhoneUpdateRequest request);

    @Transactional
    AccountResponse updateLanguage(LanguageUpdateRequest request);

    VehicleResponse getCurrentVehicle();

    VehicleResponse addVehicle(
            VehicleRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse);
}