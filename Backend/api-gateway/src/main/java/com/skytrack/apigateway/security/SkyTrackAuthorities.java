package com.skytrack.apigateway.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Maps only SkyTrack's application roles and its dedicated Gateway machine identity. */
final class SkyTrackAuthorities implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Object client = jwt.getClaims().get("azp");
        if ("api-gateway".equals(client)) {
            return List.of(new SimpleGrantedAuthority("LOCATION_READ"));
        }
        if (!"skytrack-web".equals(client) && !"analytics-preferences-service".equals(client)) {
            return List.of();
        }
        if (!Boolean.TRUE.equals(jwt.getClaims().get("email_verified"))) {
            return List.of();
        }
        if (!(jwt.getClaims().get("resource_access") instanceof Map<?, ?> resources)
                || !(resources.get("analytics-preferences-service") instanceof Map<?, ?> analytics)
                || !(analytics.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        List<GrantedAuthority> authorities = new ArrayList<>(2);
        if (roles.contains("admin")) {
            authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }
        if (roles.contains("user")) {
            authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        }
        return authorities;
    }
}
