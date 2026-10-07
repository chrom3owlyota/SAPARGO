package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.*;

public interface AccountService {
    AccountResponse getCurrentAccount();
    AccountResponse updatePhone(PhoneUpdateRequest request);
    AccountResponse updateLanguage(LanguageUpdateRequest request);
    VehicleResponse getCurrentVehicle();
    VehicleResponse addVehicle(VehicleRequest request);
}
