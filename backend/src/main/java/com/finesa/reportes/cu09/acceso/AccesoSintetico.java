package com.finesa.reportes.cu09.acceso;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Configuration(proxyBeanMethods = false)
@Profile("!cu09-microad")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class AccesoSintetico {
    @Bean
    SecurityFilterChain seguridadSintetica(HttpSecurity http, Environment entorno) throws Exception {
        Assert.state(!entorno.acceptsProfiles(Profiles.of("cu09-jdbc")),
                "El inventario JDBC publicado por HTTP requiere el perfil cu09-microad.");
        return http.authorizeHttpRequests(reglas -> reglas
                        .requestMatchers(HttpMethod.GET, "/api/auth/session", "/api/cu-09", "/api/cu-09/excel").permitAll()
                        .anyRequest().denyAll())
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }

    @RestController
    @Profile("!cu09-microad")
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class EstadoSintetico {
        @GetMapping("/api/auth/session")
        ResponseEntity<EstadoSesion> estado() {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .body(new EstadoSesion("sintetico", null, null, null, false, true, true));
        }
    }
}
