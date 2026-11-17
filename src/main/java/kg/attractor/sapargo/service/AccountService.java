package kg.attractor.sapargo.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.*;

public interface AccountService {
    AccountResponse getCurrentAccount();
    AccountResponse updatePhone(PhoneUpdateRequest request);
    AccountResponse updateLanguage(LanguageUpdateRequest request);
    AccountResponse updateName(NameUpdateRequest request);
    void changePassword(PasswordChangeRequest request);
    VehicleResponse getCurrentVehicle();
    VehicleResponse addVehicle(VehicleRequest request, HttpServletRequest httpRequest,
                               HttpServletResponse httpResponse);
    VehicleResponse updateVehicle(VehicleRequest request);
}
