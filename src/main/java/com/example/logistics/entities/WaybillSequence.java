package com.example.logistics.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

@Getter
@Setter
@Entity
public class WaybillSequence extends BaseEntity {

    @Id
    private Long id;

    @Column(nullable = false)
    private LocalDate seqDate;

    @Column(nullable = false)
    private Long lastValue = 0L;
}
