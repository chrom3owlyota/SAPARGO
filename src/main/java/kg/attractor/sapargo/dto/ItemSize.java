package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;

/** Centimetres, always length, width, height. Completeness is validated together. */
public record ItemSize(
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal lengthCm,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal widthCm,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal heightCm
) {}
