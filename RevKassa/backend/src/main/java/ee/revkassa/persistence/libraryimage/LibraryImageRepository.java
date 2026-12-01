package ee.revkassa.persistence.libraryimage;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LibraryImageRepository extends JpaRepository<LibraryImage, Long> {

    // pattern: "%word%word%" in the same form as searchName (lower case, a–z, 0–9 only, so nothing to escape)
    @Query("""
            select new ee.revkassa.persistence.libraryimage.LibraryImageSummary(i.id, i.name)
            from LibraryImage i
            where :bySearch = false or i.searchName like :pattern
            order by i.searchName, i.id
            """)
    Slice<LibraryImageSummary> findByName(boolean bySearch, String pattern, Pageable pageable);
}
