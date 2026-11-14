package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.AnimalRecipientType;

/** Returned only by authenticated, participant-only endpoints. A null type means legacy data. */
public record AnimalRecipientResponse(AnimalRecipientType type, String name, String phone,
                                      String handoverComment, boolean editable) {}
