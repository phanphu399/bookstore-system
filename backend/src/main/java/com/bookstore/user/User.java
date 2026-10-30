package com.bookstore.user;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Người dùng — docs/06 §3.1. Email luôn chuẩn hoá lowercase khi lưu. */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(length = 20)
    private String phone;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "preferred_categories", columnDefinition = "text[]")
    private List<String> preferredCategories = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "interested_skills", columnDefinition = "text[]")
    private List<String> interestedSkills = new ArrayList<>();

    @Column(name = "reading_level", length = 30)
    private String readingLevel = "ALL_LEVELS";

    @Column(name = "bio", columnDefinition = "text")
    private String bio;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(nullable = false)
    private boolean deleted = false;

    /** Lý do khoá/vô hiệu hoá tài khoản (NULL = khoá không ghi lý do) — hiển thị lại cho user/admin. */
    @Column(name = "lock_reason", length = 500)
    private String lockReason;

    /** Thời điểm xác thực email — NULL nghĩa là chưa xác thực (đăng nhập bị chặn). */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    /** SHA-256 của token xác thực email (dùng 1 lần). */
    @Column(name = "email_verify_token_hash", length = 64)
    private String emailVerifyTokenHash;

    @Column(name = "email_verify_token_expires_at")
    private Instant emailVerifyTokenExpiresAt;

    /** SHA-256 của token khôi phục mật khẩu (dùng 1 lần). */
    @Column(name = "password_reset_token_hash", length = 64)
    private String passwordResetTokenHash;

    @Column(name = "password_reset_token_expires_at")
    private Instant passwordResetTokenExpiresAt;

    /** Lần hoạt động gần nhất — presence realtime (online nếu trong ~2 phút). */
    @Column(name = "last_active_at")
    private Instant lastActiveAt;

    /** Tổng tiền các đơn DELIVERED — nguồn tính hạng thành viên (V59). */
    @Column(name = "total_spent", nullable = false, precision = 14, scale = 2)
    private java.math.BigDecimal totalSpent = java.math.BigDecimal.ZERO;

    /** Hạng thành viên: BRONZE/SILVER/GOLD/PLATINUM (V59, {@link MemberLevel}). */
    @Enumerated(EnumType.STRING)
    @Column(name = "member_level", nullable = false, length = 20)
    private MemberLevel memberLevel = MemberLevel.BRONZE;

    /** Thời điểm tính lại hạng gần nhất. */
    @Column(name = "level_updated_at")
    private Instant levelUpdatedAt;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new LinkedHashSet<>();

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim().toLowerCase();
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public String getLockReason() {
        return lockReason;
    }

    public void setLockReason(String lockReason) {
        this.lockReason = lockReason;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public String getEmailVerifyTokenHash() {
        return emailVerifyTokenHash;
    }

    public void setEmailVerifyTokenHash(String emailVerifyTokenHash) {
        this.emailVerifyTokenHash = emailVerifyTokenHash;
    }

    public Instant getEmailVerifyTokenExpiresAt() {
        return emailVerifyTokenExpiresAt;
    }

    public void setEmailVerifyTokenExpiresAt(Instant emailVerifyTokenExpiresAt) {
        this.emailVerifyTokenExpiresAt = emailVerifyTokenExpiresAt;
    }

    public String getPasswordResetTokenHash() {
        return passwordResetTokenHash;
    }

    public void setPasswordResetTokenHash(String passwordResetTokenHash) {
        this.passwordResetTokenHash = passwordResetTokenHash;
    }

    public Instant getPasswordResetTokenExpiresAt() {
        return passwordResetTokenExpiresAt;
    }

    public void setPasswordResetTokenExpiresAt(Instant passwordResetTokenExpiresAt) {
        this.passwordResetTokenExpiresAt = passwordResetTokenExpiresAt;
    }

    public Instant getLastActiveAt() {
        return lastActiveAt;
    }

    public void setLastActiveAt(Instant lastActiveAt) {
        this.lastActiveAt = lastActiveAt;
    }

    public java.math.BigDecimal getTotalSpent() {
        return totalSpent == null ? java.math.BigDecimal.ZERO : totalSpent;
    }

    public void setTotalSpent(java.math.BigDecimal totalSpent) {
        this.totalSpent = totalSpent == null ? java.math.BigDecimal.ZERO : totalSpent;
    }

    public MemberLevel getMemberLevel() {
        return memberLevel == null ? MemberLevel.BRONZE : memberLevel;
    }

    public void setMemberLevel(MemberLevel memberLevel) {
        this.memberLevel = memberLevel == null ? MemberLevel.BRONZE : memberLevel;
    }

    public Instant getLevelUpdatedAt() {
        return levelUpdatedAt;
    }

    public void setLevelUpdatedAt(Instant levelUpdatedAt) {
        this.levelUpdatedAt = levelUpdatedAt;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    public void setRoles(Set<Role> roles) {
        this.roles = roles;
    }

    public List<String> getPreferredCategories() {
        return preferredCategories == null ? new ArrayList<>() : preferredCategories;
    }

    public void setPreferredCategories(List<String> preferredCategories) {
        this.preferredCategories = preferredCategories == null ? new ArrayList<>() : preferredCategories;
    }

    public List<String> getInterestedSkills() {
        return interestedSkills == null ? new ArrayList<>() : interestedSkills;
    }

    public void setInterestedSkills(List<String> interestedSkills) {
        this.interestedSkills = interestedSkills == null ? new ArrayList<>() : interestedSkills;
    }

    public String getReadingLevel() {
        return readingLevel;
    }

    public void setReadingLevel(String readingLevel) {
        this.readingLevel = readingLevel;
    }

    public String getBio() {
        return bio;
    }

    public void setBio(String bio) {
        this.bio = bio;
    }
}