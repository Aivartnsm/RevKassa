package ee.revkassa.persistence.auditlog;

import ee.revkassa.infrastructure.security.LoginMethodEnum;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.OffsetDateTime;

// One line of the activity log. Append only; the names are copied as they were at the time
@Getter
@Setter
@Entity
@Table(name = "audit_log")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    // null: the system, or an unknown person (failed login)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private Member actor;

    @Column(name = "actor_name", length = Integer.MAX_VALUE)
    private String actorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "login_method", length = Integer.MAX_VALUE)
    private LoginMethodEnum loginMethod;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = Integer.MAX_VALUE)
    private AuditCategoryEnum category;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = Integer.MAX_VALUE)
    private AuditActionEnum action;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = Integer.MAX_VALUE)
    private AuditTargetTypeEnum targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(name = "target_name", length = Integer.MAX_VALUE)
    private String targetName;

    @Column(name = "details", length = Integer.MAX_VALUE)
    private String details;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id")
    private City city;
}
