package com.example.logistics.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class ServiceArea extends BaseEntity {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private NetworkVersion networkVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private WardCatalog ward;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Hub hub;
}
