package ee.revkassa.service;

import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckBalanceDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckBarDto;
import ee.revkassa.controller.admin.sheetimport.dto.SheetCheckMonthDto;

import java.util.List;
import java.util.Map;

/**
 * The app beside the sheet.
 *
 * @param matches    every claim and receipt of both, also the ones that are the same
 * @param names      what each member is called in the lists, by id
 * @param cityIds    where each member's new rows would go, by id
 * @param reordered  the members whose rows are in another order, by id
 * @param balances   only those that differ, like months
 * @param barMonths  the sheet's "Baar kk-aaaa" rows whose amount differs
 * @param unreadable rows that could not be read, so they are missing from matches
 */
public record SheetCheckResult(List<SheetRowMatch> matches, Map<Long, String> names, Map<Long, Long> cityIds, Map<Integer, Long> payerlessCityIds,
                               List<Long> reordered, List<SheetCheckBalanceDto> balances, List<SheetCheckMonthDto> months,
                               List<SheetCheckBarDto> barMonths, List<SheetProblem> unreadable) {

    public List<SheetRowMatch> onlyInSheet() {
        return matches.stream().filter(SheetRowMatch::isOnlyInSheet).toList();
    }

    public List<SheetRowMatch> onlyInApp() {
        return matches.stream().filter(SheetRowMatch::isOnlyInApp).toList();
    }

    public List<SheetRowMatch> changed() {
        return matches.stream().filter(SheetRowMatch::isChanged).toList();
    }

    // The city of a row that is not in the app yet, or whose payer becomes known
    public Long cityIdFor(SheetRow row) {
        return row.memberId() == null ? payerlessCityIds.get(row.row()) : cityIds.get(row.memberId());
    }
}
