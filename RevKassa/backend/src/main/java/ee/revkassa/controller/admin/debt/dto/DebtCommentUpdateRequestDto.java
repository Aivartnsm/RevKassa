package ee.revkassa.controller.admin.debt.dto;

import ee.revkassa.controller.admin.member.dto.MemberTreasurerRequestDto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

// Both texts at once: one left out is emptied
@Data
public class DebtCommentUpdateRequestDto implements Serializable {

    @Size(max = MemberTreasurerRequestDto.MAX_TEXT_LENGTH)
    private String agreement;

    @Size(max = MemberTreasurerRequestDto.MAX_TEXT_LENGTH)
    private String comment;

    @NotNull
    private Long version;
}
