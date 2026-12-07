package com.example.logistics.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class PickupAddress extends BaseEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SenderAccount senderAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private WardCatalog ward;

    @Column(nullable = false, length = 150)
    private String contactName;

    @Column(nullable = false, length = 20)
    private String contactPhone;

    @Column(nullable = false, length = 255)
    private String addressLine;

    private boolean isDefault = false;

    private boolean isActive = true;
}
