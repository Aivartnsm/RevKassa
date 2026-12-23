package ee.revkassa.testdata;

import ee.revkassa.persistence.organisation.Organisation;
import jakarta.persistence.EntityManager;

/**
 * The organisation row (payee name, IBAN) of the first active city: the one admin requests without cityId use, and
 * the home city of members made by TestData.
 */
public final class Organisations {

    private Organisations() {
    }

    public static Organisation ofFirstCity(EntityManager entityManager) {
        return entityManager.createQuery("""
                        select o from Organisation o
                        where o.city.id = (select min(c.id) from City c where c.active = true)""", Organisation.class)
                .getSingleResult();
    }
}
