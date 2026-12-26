package ee.revkassa.persistence.role;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The admin pages a role can open, in menu order. The Estonian name is the menu's, for the activity log.
 */
@Getter
@RequiredArgsConstructor
public enum AdminPageEnum {
    DASHBOARD("Ülevaade"),
    PAYMENTS("Maksed"),
    CASH("Kassa"),
    INVOICES("Arved"),
    FEES("Liikmemaks"),
    REPORTS("Aruanne"),
    PRODUCTS("Tooted"),
    DELIVERY("Tarne"),
    STOCKTAKE("Inventuur"),
    VALVE("Valve"),
    IMAGE_LIBRARY("Pildikogu"),
    EVENTS("Üritused"),
    MEMBERS("Liikmed"),
    LOGS("Logid"),
    DEVICES("Seadmed");

    private final String estonianName;
}
