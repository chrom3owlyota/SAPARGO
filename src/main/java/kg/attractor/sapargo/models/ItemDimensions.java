package kg.attractor.sapargo.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.math.BigDecimal;

@Embeddable
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ItemDimensions {
    @Column(name = "length_cm", precision = 8, scale = 2)
    private BigDecimal lengthCm;
    @Column(name = "width_cm", precision = 8, scale = 2)
    private BigDecimal widthCm;
    @Column(name = "height_cm", precision = 8, scale = 2)
    private BigDecimal heightCm;
}
