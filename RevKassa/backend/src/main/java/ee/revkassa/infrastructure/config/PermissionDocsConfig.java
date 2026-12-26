package ee.revkassa.infrastructure.config;

import ee.revkassa.infrastructure.security.AdminPermissionInterceptor;
import ee.revkassa.infrastructure.security.RequiresPermission;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.method.HandlerMethod;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Writes each admin endpoint's needed right (RequiresPermission) into Swagger, so the text cannot differ from the check.
 */
@Configuration
public class PermissionDocsConfig {

    @Bean
    public OperationCustomizer permissionDocs() {
        return (operation, handlerMethod) -> {
            AdminPermissionInterceptor.findRule(handlerMethod).ifPresent(rule -> describe(operation, handlerMethod, rule));
            return operation;
        };
    }

    private static void describe(Operation operation, HandlerMethod handlerMethod, RequiresPermission rule) {
        String pages = rule.value().length == 0 ? "any page"
                : Arrays.stream(rule.value()).map(Enum::name).collect(Collectors.joining(" or "));
        String level = handlerMethod.hasMethodAnnotation(GetMapping.class) ? "VIEW" : "EDIT";
        String description = operation.getDescription() == null ? "" : operation.getDescription() + " ";
        operation.setDescription(description + "Open to ADMIN and to roles with " + level + " on " + pages + " (city: " + rule.city() + ").");
        ApiResponse forbidden = operation.getResponses() == null ? null : operation.getResponses().get("403");
        if (forbidden != null) {
            forbidden.setDescription(forbidden.getDescription() + "; no right to this page, level or city (167)");
        }
    }
}
