package ee.revkassa.controller.admin.cash.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * An admin's change to the cash box. WITHDRAWAL and DEPOSIT: amountCents is the amount taken out or put in (> 0).
 * COUNT: amountCents is how much was counted in the box; the server records the difference as a correction.
 */
@Data
public class CashMovementRequestDto implements Serializable {

    @NotNull
    private CashActionEnum action;

    @NotNull
    @PositiveOrZero
    @Max(100_000_000)
    private Long amountCents;

    @NotBlank
    @Size(max = 300)
    private String note;

    public enum CashActionEnum {
        WITHDRAWAL,
        DEPOSIT,
        COUNT
    }
}
