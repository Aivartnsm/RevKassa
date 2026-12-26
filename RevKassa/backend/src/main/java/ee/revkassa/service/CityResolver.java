package ee.revkassa.service;

import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.infrastructure.exception.PrimaryKeyNotFoundException;
import ee.revkassa.infrastructure.security.DeviceService;
import ee.revkassa.persistence.city.City;
import ee.revkassa.persistence.city.CityRepository;
import ee.revkassa.persistence.member.Member;
import ee.revkassa.persistence.trusteddevice.TrustedDevice;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Which city a request works in (B52a). Services call this; it returns entities, so it is used inside their
 * transactions and never by controllers directly.
 * <ul>
 *   <li>Admin pages work on one city at a time, given as cityId. Until the frontend sends it (F56), a request without
 *   it means the first active city. Inactive cities stay open to admins: their history must stay readable.</li>
 *   <li>A member on a bar tablet is always in the tablet's city, whatever the request says. Elsewhere (a phone) the
 *   member picks an active city, and without a choice is in their home city.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class CityResolver {

    private final CityRepository cityRepository;
    private final DeviceService deviceService;

    public City getAdminCity(Long cityId) {
        if (cityId == null) {
            return getFirstActiveCity();
        }
        return getValidCityBy(cityId);
    }

    public City getMemberCity(Member member, String deviceToken, Long requestedCityId) {
        Optional<City> deviceCity = findDeviceCity(deviceToken);
        if (deviceCity.isPresent()) {
            return deviceCity.get();
        }
        if (requestedCityId == null) {
            return member.getHomeCity();
        }
        return getValidActiveCityBy(requestedCityId);
    }

    public Optional<City> findDeviceCity(String deviceToken) {
        return deviceService.findTrusted(deviceToken).map(TrustedDevice::getCity);
    }

    // CityService keeps at least one city active
    public City getFirstActiveCity() {
        return cityRepository.findAllActive().stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No active city: run docs/database/2_create.sql"));
    }

    public City getValidActiveCityBy(Long cityId) {
        City city = getValidCityBy(cityId);
        if (!city.getActive()) {
            throw new ForbiddenException(Error.CITY_NOT_ACTIVE);
        }
        return city;
    }

    // Active or not
    public City getValidCityBy(Long cityId) {
        return cityRepository.findById(cityId)
                .orElseThrow(() -> new PrimaryKeyNotFoundException(Error.ENTRY_NOT_FOUND));
    }
}
