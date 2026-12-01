package ee.revkassa.controller.admin.valve.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

// The levels whose members may keep watch; replaces the whole list. Empty = admins only
@Data
public class ValveLevelsUpdateRequestDto implements Serializable {
    @NotNull
    @Size(max = 100)
    private List<@NotNull Long> levelIds;
}
