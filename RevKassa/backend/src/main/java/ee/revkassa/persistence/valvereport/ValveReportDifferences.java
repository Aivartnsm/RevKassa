package ee.revkassa.persistence.valvereport;

// How many products of a report were counted differently from the stock
public record ValveReportDifferences(Long reportId, Long productsDiffering) {
}
