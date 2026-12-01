package ee.revkassa.controller.admin.imagelibrary.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

// The picture and its thumbnail: GET /api/admin/image-library/{imageId}/image and /thumbnail
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LibraryImageDto implements Serializable {
    private Long imageId;
    private String name;
}
