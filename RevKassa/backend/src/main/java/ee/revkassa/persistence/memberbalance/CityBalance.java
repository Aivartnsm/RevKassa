package ee.revkassa.persistence.memberbalance;

import ee.revkassa.persistence.city.City;

// One member's balance in one city
public record CityBalance(City city, Long balanceCents) {
}
