package ee.revkassa.service;

import ee.revkassa.persistence.city.City;

import java.util.List;
import java.util.Map;

/**
 * Who gets the sheet's rows and where they go.
 *
 * @param problems        also the reader's
 * @param payerlessCities the city of each receipt without a payer, by its row
 */
public record SheetImportPlan(List<SheetMember> members, List<SheetProblem> problems, Map<Integer, City> payerlessCities) {

    public boolean isBlocked() {
        return problems.stream().anyMatch(problem -> problem.kind().isBlocking());
    }
}
