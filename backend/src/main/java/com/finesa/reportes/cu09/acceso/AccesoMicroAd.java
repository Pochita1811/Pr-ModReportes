package com.finesa.reportes.cu09.acceso;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
@Profile("cu09-microad")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class AccesoMicroAd {
    private final ClienteMicroAd cliente;
    private final HttpSessionSecurityContextRepository sesiones;
    private final HttpSessionCsrfTokenRepository tokens;
    private final PermisosCu09 permisos;
    private final boolean inventarioJdbc;

    AccesoMicroAd(ClienteMicroAd cliente, HttpSessionSecurityContextRepository sesiones,
                  HttpSessionCsrfTokenRepository tokens, PermisosCu09 permisos,
                  Environment entorno) {
        this.cliente = cliente;
        this.sesiones = sesiones;
        this.tokens = tokens;
        this.permisos = permisos;
        this.inventarioJdbc = entorno.acceptsProfiles(Profiles.of("cu09-jdbc"));
    }

    @GetMapping("/session")
    ResponseEntity<EstadoSesion> estado(Authentication autenticacion, CsrfToken csrf) {
        String usuario = autenticacion == null ? null : autenticacion.getName();
        PermisosCu09.Derechos derechos = permisos.obtener(autenticacion);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new EstadoSesion("microad", usuario, csrf.getToken(), csrf.getHeaderName(), inventarioJdbc,
                        derechos.consultar(), derechos.exportar()));
    }

    @PostMapping("/login")
    ResponseEntity<Void> entrar(@RequestBody Credenciales entrada, HttpServletRequest peticion,
                                 HttpServletResponse respuesta) {
        if (entrada.usuario() == null || entrada.usuario().isBlank() || entrada.usuario().length() > 256
                || entrada.password() == null || entrada.password().isBlank() || entrada.password().length() > 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Introduce el usuario y la contraseña.");
        }
        ClienteMicroAd.Identidad identidad = cliente.autenticar(entrada.usuario().strip(), entrada.password());
        peticion.changeSessionId();
        tokens.saveToken(null, peticion, respuesta);
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identidad, null, List.of()));
        SecurityContextHolder.setContext(contexto);
        sesiones.saveContext(contexto, peticion, respuesta);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    record Credenciales(String usuario, String password) {
    }
}
