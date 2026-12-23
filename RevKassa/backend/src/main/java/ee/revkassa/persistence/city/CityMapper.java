package ee.revkassa.persistence.city;

import ee.revkassa.controller.admin.city.dto.CityDto;
import ee.revkassa.controller.city.dto.CityOptionDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CityMapper {

    @Mapping(source = "id", target = "cityId")
    @Mapping(source = "name", target = "name")
    @Mapping(source = "active", target = "active")
    @Mapping(target = "memberCount", ignore = true)
    CityDto toCityDto(City city);

    @Mapping(source = "id", target = "cityId")
    @Mapping(source = "name", target = "name")
    CityOptionDto toCityOptionDto(City city);

    List<CityOptionDto> toCityOptionDtos(List<City> cities);
}
