package ee.revkassa.persistence.valvelevel;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// A level whose members may keep watch (valve) in one city. Admins always may, whatever their level
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "valve_level")
public class ValveLevel {
    @EmbeddedId
    private ValveLevelId id;

    public ValveLevel(Long cityId, Long levelId) {
        this.id = new ValveLevelId(cityId, levelId);
    }
}
