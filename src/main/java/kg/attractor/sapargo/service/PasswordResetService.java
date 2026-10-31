package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PasswordResetConfirmRequest;

public interface PasswordResetService {
    void requestReset(String email);
    void checkToken(String token);
    void resetPassword(PasswordResetConfirmRequest request);
}