package com.example.logistics.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class ComplaintEvidence {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Complaint complaint;

    @Column(nullable = false, length = 500)
    private String fileUrl;

    @Column(nullable = false, length = 20)
    private String fileType;
}
