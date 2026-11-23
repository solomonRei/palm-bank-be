package com.palm.iam.entity;

import com.palm.iam.model.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.EnumSet;
import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "app_user")
public class UserEntity {

    @Id
    @Column(length = 64)
    private String username;

    @Column(nullable = false, length = 128)
    private String displayName;

    @Column(nullable = false)
    private boolean active;

    /** FA only: the Home Office user the advisor reports to. */
    @Column(length = 64)
    private String supervisor;

    /** CLIENT only: the party whose accounts this user may see and use. */
    private Long partyId;

    public boolean has(Role role) {
        return active && roles.contains(role);
    }

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "app_user_role", joinColumns = @JoinColumn(name = "username"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 16)
    private Set<Role> roles = EnumSet.noneOf(Role.class);
}
