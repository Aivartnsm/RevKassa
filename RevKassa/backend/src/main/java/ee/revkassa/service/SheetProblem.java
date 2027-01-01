package ee.revkassa.service;

/**
 * @param page the sheet's page
 * @param row  its row; null when the problem is not in one row
 * @param name whose row it is; null when there is no name
 */
public record SheetProblem(SheetProblemEnum kind, String page, Integer row, String name) {
}
