package ee.revkassa.controller.admin.membershiplevel.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * How the treasurer's rules treat members of the level (B56), in answers and in requests.
 */
@Data
public class LevelTreasurerDto implements Serializable {

    @NotNull
    private Boolean paysDues;

    // Share of a repart in percent; null = not on repart lists
    @Min(1)
    @Max(100)
    private Integer repartPercent;
}
