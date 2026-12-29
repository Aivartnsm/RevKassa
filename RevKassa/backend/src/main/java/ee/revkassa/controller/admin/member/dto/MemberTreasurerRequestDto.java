package ee.revkassa.controller.admin.member.dto;

import ee.revkassa.persistence.member.MainUnitEnum;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * All of the treasurer's data at once: a field left out is emptied. Leave the whole object out to change none of it.
 */
@Data
public class MemberTreasurerRequestDto implements Serializable {

    public static final int MAX_TEXT_LENGTH = 1000;

    // "Perenimi, Eesnimi", unique regardless of case
    @Size(max = MemberCreateRequestDto.MAX_NAME_LENGTH)
    private String registerName;

    private MainUnitEnum mainUnit;

    // An inactive city only if the member already has it
    @Positive
    private Long conventCityId;

    @Positive
    private Long residenceCityId;

    @NotNull
    private Boolean resigned;

    private LocalDate resignedOn;

    @NotNull
    private Boolean deceased;

    // The last day the exemption holds; 9999-12-31 = no end
    private LocalDate duesExemptUntil;

    private LocalDate repartExemptUntil;

    @Size(max = MAX_TEXT_LENGTH)
    private String agreement;

    @Size(max = MAX_TEXT_LENGTH)
    private String comment;

    @NotNull
    private Boolean disciplined;

    // Reported as field "treasurer.resignedOnAllowed" in ApiError.fieldErrors
    @AssertTrue(message = "a date needs resigned = true")
    @SuppressWarnings("unused") // called by Bean Validation
    private boolean isResignedOnAllowed() {
        return resignedOn == null || !Boolean.FALSE.equals(resigned);
    }
}
