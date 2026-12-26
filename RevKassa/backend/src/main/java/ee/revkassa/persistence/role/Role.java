package ee.revkassa.persistence.role;

import ee.revkassa.persistence.city.City;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.Map;

/**
 * Admin rights an admin puts together and gives to members: which admin pages, at which level, in which city.
 * Not to be confused with the built-in member.role (MemberRoleEnum), whose ADMIN may do everything everywhere.
 */
@Getter
@Setter
@Entity
@Table(name = "role")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "name", nullable = false, length = Integer.MAX_VALUE)
    private String name;

    // null = every city
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id")
    private City city;

    // Table role_permission. A part of the role, not an entity: changing only these raises the role's version too, so
    // an admin with an outdated form cannot overwrite them. A page that is missing is closed
    @ElementCollection
    @CollectionTable(name = "role_permission", joinColumns = @JoinColumn(name = "role_id", nullable = false))
    @MapKeyColumn(name = "page")
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "level", nullable = false)
    @Enumerated(EnumType.STRING)
    private Map<AdminPageEnum, PermissionLevelEnum> permissions = new EnumMap<>(AdminPageEnum.class);

    @NotNull
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @NotNull
    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
