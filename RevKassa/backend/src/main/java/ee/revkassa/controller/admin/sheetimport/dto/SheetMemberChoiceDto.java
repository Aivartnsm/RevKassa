package ee.revkassa.controller.admin.sheetimport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

// Replaces the preview's guesses for one person
@Data
public class SheetMemberChoiceDto implements Serializable {

    // As in the preview
    @NotBlank
    @Size(max = 200)
    private String registerName;

    // Active; all of the person's claims and receipts go there
    @NotNull
    @Positive
    private Long cityId;

    // The account that gets the rows; null = make a new member
    @Positive
    private Long memberId;
}
