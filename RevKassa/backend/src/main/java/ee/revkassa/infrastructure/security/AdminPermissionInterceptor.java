package ee.revkassa.infrastructure.security;

import ee.revkassa.infrastructure.error.Error;
import ee.revkassa.infrastructure.exception.BadRequestException;
import ee.revkassa.infrastructure.exception.ForbiddenException;
import ee.revkassa.persistence.role.AdminPageEnum;
import ee.revkassa.persistence.role.PermissionLevelEnum;
import ee.revkassa.service.CityResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.NumberUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Checks each /api/admin request against the rights its controller asks for (RequiresPermission): the page, VIEW or
 * EDIT, and the city. SecurityConfig has already let in only password sessions with some admin right. An endpoint that
 * asks for nothing is closed to everyone but ADMIN, so a forgotten annotation never opens anything.
 */
@Slf4j
@RequiredArgsConstructor
public class AdminPermissionInterceptor implements HandlerInterceptor {

    private static final String CITY_PARAMETER = "cityId";

    private final AdminRightsService adminRightsService;
    private final AdminRecordCities adminRecordCities;
    private final CityResolver cityResolver;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        MemberPrincipal principal = (MemberPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        AdminRights rights = adminRightsService.rightsOf(principal);
        if (!rights.admin() && !isAllowed(rights, findRule(handlerMethod), request)) {
            log.warn("Admin request refused: memberId={}, method={}, path={}", principal.memberId(), request.getMethod(),
                    request.getRequestURI());
            throw new ForbiddenException(Error.PERMISSION_DENIED);
        }
        return true;
    }

    // The method's own annotation wins over the class's; empty = only for ADMIN
    public static Optional<RequiresPermission> findRule(HandlerMethod handlerMethod) {
        if (handlerMethod.hasMethodAnnotation(AdminOnly.class)) {
            return Optional.empty();
        }
        return Optional.ofNullable(handlerMethod.getMethodAnnotation(RequiresPermission.class))
                .or(() -> Optional.ofNullable(handlerMethod.getBeanType().getAnnotation(RequiresPermission.class)));
    }

    private boolean isAllowed(AdminRights rights, Optional<RequiresPermission> rule, HttpServletRequest request) {
        if (rule.isEmpty()) {
            return false;
        }
        List<AdminPageEnum> pages = List.of(rule.get().value());
        PermissionLevelEnum level = levelFor(request);
        // Before any lookup, so that without the right nobody learns which records exist
        if (!rights.allowInSomeCity(pages, level)) {
            return false;
        }
        for (Map.Entry<String, String> pathVariable : pathVariablesOf(request).entrySet()) {
            if (adminRecordCities.hasCity(pathVariable.getKey())) {
                // No such record: the controller answers 404
                return adminRecordCities.findCityId(pathVariable.getKey(), toId(pathVariable.getValue()))
                        .map(cityId -> rights.allowIn(cityId, pages, level))
                        .orElse(true);
            }
        }
        String cityId = request.getParameter(CITY_PARAMETER);
        boolean cityGiven = cityId != null && !cityId.isEmpty();
        return switch (rule.get().city()) {
            case ONE_CITY -> rights.allowIn(cityGiven ? toId(cityId) : cityResolver.getFirstActiveCity().getId(), pages, level);
            case ALL_UNLESS_GIVEN -> cityGiven
                    ? rights.allowIn(toId(cityId), pages, level) : rights.allowInEveryCity(pages, level);
            case SHARED -> true;
        };
    }

    private static PermissionLevelEnum levelFor(HttpServletRequest request) {
        boolean reading = HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
        return reading ? PermissionLevelEnum.VIEW : PermissionLevelEnum.EDIT;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> pathVariablesOf(HttpServletRequest request) {
        return (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
    }

    // Read exactly as Spring reads it for the controller, so both always mean the same city or record
    private static Long toId(String text) {
        try {
            return NumberUtils.parseNumber(text, Long.class);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(Error.INVALID_REQUEST);
        }
    }
}
