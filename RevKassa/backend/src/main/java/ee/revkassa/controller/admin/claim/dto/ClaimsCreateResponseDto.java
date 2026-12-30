package ee.revkassa.controller.admin.claim.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimsCreateResponseDto implements Serializable {
    // In the order of the request
    private List<Long> claimIds;
}
