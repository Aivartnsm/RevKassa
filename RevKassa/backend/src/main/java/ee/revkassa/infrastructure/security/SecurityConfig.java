package ee.revkassa.infrastructure.security;

import ee.revkassa.persistence.member.MemberRepository;
import ee.revkassa.service.CityResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.servlet.handler.MappedInterceptor;

/**
 * Session cookie login for the Vue SPA. Login and logout are our own endpoints in AuthController
 * (PIN on a trusted device, or email + password), so Spring's form login, basic auth and logout are off.
 * CSRF stays on: Spring sends the XSRF-TOKEN cookie, the SPA sends it back in the X-XSRF-TOKEN header.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SecurityContextRepository securityContextRepository,
                                                   CsrfTokenRepository csrfTokenRepository,
                                                   SecurityErrorHandler securityErrorHandler,
                                                   MemberRepository memberRepository,
                                                   LoginSessionService loginSessionService,
                                                   AdminRightsService adminRightsService) {
        // Created here, not as a bean: a Filter bean would also be registered as a servlet filter outside security
        ActiveMemberFilter activeMemberFilter =
                new ActiveMemberFilter(memberRepository, loginSessionService, securityErrorHandler);
        http
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokenRepository))
                .securityContext(context -> context.securityContextRepository(securityContextRepository))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/auth/**").permitAll()
                        // Any admin right opens the door; AdminPermissionInterceptor checks the page and the city
                        .requestMatchers("/api/admin/**").access((authentication, context) ->
                                new AuthorizationDecision(hasAdminRights(authentication.get(), adminRightsService)))
                        .requestMatchers("/api/**").authenticated()
                        // Swagger UI, actuator health and (later) the built frontend
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .addFilterBefore(activeMemberFilter, AuthorizationFilter.class)
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }

    // Not a component of its own: web slice tests would create it without its repositories
    @Bean
    public MappedInterceptor adminPermissionInterceptor(AdminRightsService adminRightsService,
                                                        AdminRecordCities adminRecordCities, CityResolver cityResolver) {
        return new MappedInterceptor(new String[]{"/api/admin/**"},
                new AdminPermissionInterceptor(adminRightsService, adminRecordCities, cityResolver));
    }

    private static boolean hasAdminRights(Authentication authentication, AdminRightsService adminRightsService) {
        return authentication != null && authentication.getPrincipal() instanceof MemberPrincipal principal
                && !adminRightsService.rightsOf(principal).isEmpty();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    // A bean, so LoginSessionService can replace the token at login and remove it at logout. Secure follows the
    // setting, not the request: behind the Cloudflare Tunnel the app itself is reached over plain HTTP (B21)
    @Bean
    public CsrfTokenRepository csrfTokenRepository(@Value("${revkassa.secure-cookies}") boolean secureCookies) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie.secure(secureCookies));
        return repository;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
