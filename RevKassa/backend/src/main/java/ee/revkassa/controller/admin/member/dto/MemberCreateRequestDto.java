package ee.revkassa.controller.admin.member.dto;

import ee.revkassa.persistence.member.MemberRoleEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * A new member is always active (the invite goes out at once, if there is an email). No password: the member sets it with the invite link.
 * Without an email the member gets neither an invite nor a PIN: they cannot log in.
 * levelId may be left out: then the member gets the first active level; homeCityId likewise the first active city.
 */
@Data
public class MemberCreateRequestDto implements Serializable {

    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_EMAIL_LENGTH = 254;

    @NotBlank
    @Size(max = MAX_NAME_LENGTH)
    private String displayName;

    // Empty or null = none; an admin must have one
    @Email
    @Size(max = MAX_EMAIL_LENGTH)
    private String email;

    @NotNull
    private MemberRoleEnum role;

    @NotNull
    private Boolean feeExempt;

    // "35€ klubi"; false when left out
    private Boolean flatFeeClub;

    @Positive
    private Long levelId;

    @Positive
    private Long homeCityId;

    // May be left out
    @Valid
    private MemberTreasurerRequestDto treasurer;
}
