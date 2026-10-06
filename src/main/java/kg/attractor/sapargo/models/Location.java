package kg.attractor.sapargo.models;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Embeddable
public class Location {

    private String label;

    private BigDecimal latitude;

    private BigDecimal longitude;

    private String localityKey;

    private String localityName;
}