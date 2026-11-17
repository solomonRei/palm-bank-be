package com.palm.persistence.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class ReasonEmbeddable {

    @Column(name = "code", length = 48)
    private String code;

    @Column(name = "message", length = 500)
    private String message;

    @Column(name = "rule_name", length = 64)
    private String ruleName;
}
