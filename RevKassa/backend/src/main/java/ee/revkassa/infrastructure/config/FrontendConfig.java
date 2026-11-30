package ee.revkassa.infrastructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Serves the Vue app built into the jar (B20: bootJar copies frontend/dist to static/). The app uses history-mode
 * routes, so a deep link such as /account or /admin/members gets index.html and the Vue router shows the page.
 * API, actuator and Swagger paths never fall back to index.html: an unknown one stays a 404 (or 401 for /api).
 * Built assets have content hashes in their names and are cached for a year; index.html is always revalidated, so
 * a new release is picked up at once.
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private static final String STATIC_LOCATION = "classpath:/static/";
    private static final String INDEX_HTML = "static/index.html";
    private static final Duration ASSET_CACHE = Duration.ofDays(365);
    private static final List<String> NO_FALLBACK_PREFIXES = List.of("api/", "actuator", "swagger-ui", "v3/api-docs");

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(STATIC_LOCATION + "assets/")
                .setCacheControl(CacheControl.maxAge(ASSET_CACHE).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC_LOCATION)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new AppRouteResolver());
    }

    /**
     * A real file (favicon, fonts) is served as it is; any other path that looks like an app route gets index.html.
     */
    static class AppRouteResolver extends PathResourceResolver {

        // "/" and "/admin/members" are routes; "/favicon.svg" is a file, served if it exists and 404 if not. Checking
        // the route first also keeps a folder (e.g. "assets") from being served as if it were a file.
        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            if (isAppRoute(resourcePath)) {
                return indexHtml();
            }
            if (isNeverFallback(resourcePath)) {
                return null;
            }
            Resource file = location.createRelative(resourcePath);
            return file.exists() && file.isReadable() ? file : null;
        }

        private static boolean isNeverFallback(String resourcePath) {
            return NO_FALLBACK_PREFIXES.stream().anyMatch(resourcePath::startsWith);
        }

        // A path whose last part has no file extension is an app route
        private static boolean isAppRoute(String resourcePath) {
            if (isNeverFallback(resourcePath)) {
                return false;
            }
            String lastSegment = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
            return !lastSegment.contains(".");
        }

        private static Resource indexHtml() {
            Resource index = new ClassPathResource(INDEX_HTML);
            return index.exists() ? index : null;
        }
    }
}
