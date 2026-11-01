package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.FavoriteCreateRequest;
import kg.attractor.sapargo.dto.FavoriteResponse;

import java.util.List;
import java.util.UUID;

public interface FavoriteService {

    FavoriteResponse add(FavoriteCreateRequest request);

    List<FavoriteResponse> getMine();

    void remove(UUID favoriteId);
}