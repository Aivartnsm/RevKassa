package ee.revkassa.persistence.libraryimage;

import ee.revkassa.persistence.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.OffsetDateTime;

/**
 * A cut-out product picture in the image library (table image_library). The admin picks one for a product, which gets
 * its own copy, so renaming or deleting here never changes a product. The picture is never changed after upload.
 */
@Getter
@Setter
@Entity
@Table(name = "image_library")
public class LibraryImage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @Column(name = "name", nullable = false, length = Integer.MAX_VALUE)
    private String name;

    // The name in lower case without accents and punctuation, what the search compares with
    @NotNull
    @Column(name = "search_name", nullable = false, length = Integer.MAX_VALUE)
    private String searchName;

    // image/png or image/jpeg, for both the picture and its thumbnail
    @NotNull
    @Column(name = "content_type", nullable = false, length = Integer.MAX_VALUE)
    private String contentType;

    @NotNull
    @Column(name = "image_data", nullable = false)
    private byte[] imageData;

    @NotNull
    @Column(name = "thumbnail_data", nullable = false)
    private byte[] thumbnailData;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private Member createdBy;

    @NotNull
    @ColumnDefault("now()")
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
