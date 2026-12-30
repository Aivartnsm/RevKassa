package ee.revkassa.controller.admin.claim.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

// One page of the treasurer's claims
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimPageDto implements Serializable {
    private List<ClaimDto> claims;
    private Integer page;
    private Boolean hasNext;
}
