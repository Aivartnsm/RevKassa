package ee.revkassa.controller.admin.imagelibrary.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// One page of the image library, by name
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LibraryImagePageDto implements Serializable {
    private List<LibraryImageDto> images;
    private Integer page;
    private Boolean hasNext;
}
