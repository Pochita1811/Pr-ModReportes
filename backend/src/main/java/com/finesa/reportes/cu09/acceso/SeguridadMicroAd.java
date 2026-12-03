package com.finesa.reportes.cu09.acceso;

import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration(proxyBeanMethods = false)
@Profile("cu09-microad")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SeguridadMicroAd {
    static final String PERMISO = "CU09_CONSULTAR";

    @Bean
    HttpSessionSecurityContextRepository contextoSesion() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    HttpSessionCsrfTokenRepository tokensCsrf() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityFilterChain cadenaMicroAd(HttpSecurity http, HttpSessionSecurityContextRepository sesiones,
                                     HttpSessionCsrfTokenRepository tokens) throws Exception {
        return http.authorizeHttpRequests(reglas -> reglas
                        .requestMatchers(HttpMethod.GET, "/api/auth/session").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/cu-09", "/api/cu-09/excel").hasAuthority(PERMISO)
                        .anyRequest().denyAll())
                .securityContext(contexto -> contexto.securityContextRepository(sesiones))
                .csrf(csrf -> csrf.csrfTokenRepository(tokens))
                .exceptionHandling(errores -> errores.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(salida -> salida.logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .build();
    }
}
