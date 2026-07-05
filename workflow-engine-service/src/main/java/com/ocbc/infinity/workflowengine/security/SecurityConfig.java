package com.ocbc.infinity.workflowengine.security;

import java.util.Collection;
import java.util.List;

import com.ocbc.infinity.workflowengine.common.WorkflowConstants;
import com.ocbc.infinity.workflowengine.config.WorkflowEngineProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(JwtKeyProvider keyProvider) {
        return keyProvider::decode;
    }

    @Bean
    Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter(
            WorkflowEngineProperties properties
    ) {
        return jwt -> {
            var groups = claimAsStringList(jwt, properties.getSecurity().getJwt().getGroupsClaim());
            Collection<GrantedAuthority> authorities = groups.stream()
                    .map(group -> WorkflowConstants.GROUP_AUTHORITY_PREFIX + group)
                    .map(SimpleGrantedAuthority::new)
                    .map(GrantedAuthority.class::cast)
                    .toList();
            var username = firstNonBlank(jwt.getClaimAsString("preferred_username"), jwt.getSubject());
            return new JwtAuthenticationToken(jwt, authorities, username);
        };
    }

    @SuppressWarnings("unchecked")
    private static List<String> claimAsStringList(Jwt jwt, String claimName) {
        var claim = jwt.getClaims().get(claimName);
        if (claim instanceof List<?> values) {
            return values.stream().map(String::valueOf).toList();
        }
        if (claim instanceof String singleValue && !singleValue.isBlank()) {
            return List.of(singleValue.split(","));
        }
        return List.of();
    }

    private static String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }
}
