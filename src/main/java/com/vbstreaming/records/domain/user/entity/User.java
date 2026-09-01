package com.vbstreaming.records.domain.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id @UuidGenerator
    private UUID id;
    @Column(nullable = false, length = 50) private String name;
    @Column(nullable = false, length = 254, unique = true) private String email;
    @JdbcTypeCode(Types.CHAR)
    @Column(name = "student_number", nullable = false, length = 5) private String studentNumber;
    @Column(name = "password_hash", nullable = false, columnDefinition = "text") private String passwordHash;
    @Column(name = "email_verified_at") private Instant emailVerifiedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public User(String name, String email, String studentNumber, String passwordHash) {
        this.name = name;
        this.email = email;
        this.studentNumber = studentNumber;
        this.passwordHash = passwordHash;
    }

    @PrePersist
    void onCreate() { if (createdAt == null) createdAt = Instant.now(); }

    public boolean isEmailVerified() { return emailVerifiedAt != null; }
    public void verifyEmail(Instant now) { if (emailVerifiedAt == null) emailVerifiedAt = now; }
    public void updateProfile(String name, String studentNumber) { this.name = name; this.studentNumber = studentNumber; }
    public void changePassword(String passwordHash) { this.passwordHash = passwordHash; }
}
