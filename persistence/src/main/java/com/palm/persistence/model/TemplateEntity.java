package com.palm.persistence.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transfer_template")
public class TemplateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private Long fromAccountId;

    private Long toAccountId;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "template_instruction", joinColumns = @JoinColumn(name = "template_id"))
    @OrderColumn(name = "idx")
    @Column(name = "instruction", length = 255)
    private List<String> instructions = new ArrayList<>();
}
