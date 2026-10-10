package kg.attractor.sapargo.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kg.attractor.sapargo.dto.AccountResponse;
import kg.attractor.sapargo.dto.RegisterRequest;

public interface AuthService {
    AccountResponse register(RegisterRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse);
}
