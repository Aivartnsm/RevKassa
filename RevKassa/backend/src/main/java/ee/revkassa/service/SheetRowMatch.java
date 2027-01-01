package ee.revkassa.service;

import ee.revkassa.persistence.sheetimport.LedgerRow;

/**
 * A row of the sheet and the same row of the app. One of them is null when the other side does not have it.
 *
 * @param same nothing that is compared differs
 */
public record SheetRowMatch(SheetRowKindEnum kind, SheetRow sheet, LedgerRow app, boolean same) {

    public boolean isOnlyInSheet() {
        return app == null;
    }

    public boolean isOnlyInApp() {
        return sheet == null;
    }

    public boolean isChanged() {
        return sheet != null && app != null && !same;
    }
}
