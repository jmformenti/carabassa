package org.atypical.carabassa.security.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/** A token that a user has created to use the API without the password. Only its hash is saved. */
@Entity
@Table(name = "PERSONAL_TOKENS", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }))
@SequenceGenerator(name = "personal_token_id_gen", sequenceName = "personal_token_sequence", allocationSize = 1)
@Getter
@NoArgsConstructor
public class PersonalTokenEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO, generator = "personal_token_id_gen")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(unique = true, nullable = false, length = 64)
    private String tokenHash;

    /** If not, it only reads. The default is for the tokens that were in the database before this column. */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean writable;

    /** Null if it never does. */
    @Column
    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt;

    public PersonalTokenEntity(UserEntity user, String name, String tokenHash, boolean writable, Instant expiresAt) {
        this.user = user;
        this.name = name;
        this.tokenHash = tokenHash;
        this.writable = writable;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return expiresAt != null && !expiresAt.isAfter(Instant.now());
    }

    @PrePersist
    public void onPrePersist() {
        this.createdAt = Instant.now();
    }

}
