package ee.revkassa.persistence.role;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// EDIT includes VIEW
@Getter
@RequiredArgsConstructor
public enum PermissionLevelEnum {
    VIEW("vaatab"),
    EDIT("muudab");

    // For the activity log
    private final String estonianName;
}
