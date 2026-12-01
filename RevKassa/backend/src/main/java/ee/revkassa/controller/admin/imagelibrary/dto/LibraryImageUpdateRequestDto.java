package ee.revkassa.controller.admin.imagelibrary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class LibraryImageUpdateRequestDto implements Serializable {
    @NotBlank
    @Size(max = 100)
    private String name;
}
