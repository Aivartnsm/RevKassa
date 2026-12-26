package ee.revkassa.infrastructure.security;

import ee.revkassa.persistence.role.AdminPageEnum;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opens an admin endpoint to members whose roles have the right to its page: GET needs VIEW, everything else EDIT.
 * On a method it replaces the one on the class. ADMIN needs no role. See AdminPermissionInterceptor.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    // One of them is enough, for data that several pages show; empty = any admin page
    AdminPageEnum[] value();

    CityScopeEnum city() default CityScopeEnum.ONE_CITY;
}
