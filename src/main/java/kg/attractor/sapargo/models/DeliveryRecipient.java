package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.AnimalRecipientType;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter @Setter @NoArgsConstructor
public class DeliveryRecipient {
    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_type", length = 16)
    private AnimalRecipientType type;
    @Column(name = "recipient_name", length = 100)
    private String name;
    @Column(name = "recipient_phone", length = 20)
    private String phone;
    @Column(name = "handover_comment", length = 1000)
    private String handoverComment;
}
