package ee.revkassa.persistence.valvelevel;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
@Embeddable
public class ValveLevelId implements Serializable {

    @Column(name = "city_id", nullable = false)
    private Long cityId;

    @Column(name = "level_id", nullable = false)
    private Long levelId;

}
