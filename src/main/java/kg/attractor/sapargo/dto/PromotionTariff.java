package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.PromotionKind;
import java.math.BigDecimal;

public record PromotionTariff(PromotionKind kind, BigDecimal price) { }
