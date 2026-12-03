package com.finesa.reportes.cu09.acceso;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("cu09-microad")
class ClienteMicroAd {
    private final RestClient http;
    private final URI endpoint;
    private final SecretKeySpec llave;
    private final IvParameterSpec vector;

    @Autowired
    ClienteMicroAd(RestClient.Builder builder, @Value("${cu09.microad.url}") String url,
                   @Value("${cu09.microad.key}") String key, @Value("${cu09.microad.iv}") String iv,
                   @Value("${cu09.microad.http-interno}") boolean httpInterno) {
        this(clienteConLimites(builder), url, key, iv, httpInterno);
    }

    ClienteMicroAd(RestClient http, String url, String key, String iv, boolean httpInterno) {
        this.http = http;
        Assert.hasText(url, "Falta la URL de MicroAD de pruebas");
        endpoint = URI.create(url);
        boolean transporteValido = "https".equalsIgnoreCase(endpoint.getScheme())
                || httpInterno && "http".equalsIgnoreCase(endpoint.getScheme());
        Assert.isTrue(transporteValido && endpoint.getHost() != null
                && endpoint.getUserInfo() == null && endpoint.getFragment() == null && endpoint.getQuery() == null,
                "Configura una URL MicroAD sin credenciales ni parámetros. HTTP requiere habilitación explícita.");
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] ivBytes = iv.getBytes(StandardCharsets.UTF_8);
        Assert.isTrue(keyBytes.length == 16 || keyBytes.length == 24 || keyBytes.length == 32,
                "Falta una clave AES válida de MicroAD");
        Assert.isTrue(ivBytes.length == 16, "Falta un vector AES válido de MicroAD");
        llave = new SecretKeySpec(keyBytes, "AES");
        vector = new IvParameterSpec(ivBytes);
    }

    Identidad autenticar(String usuario, String contraseña) {
        try {
            Identidad identidad = http.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                    .body(new Solicitud(cifrar(usuario), cifrar(contraseña))).retrieve().body(Identidad.class);
            if (identidad == null || !"success".equals(identidad.statusProcess())
                    || identidad.usuario() == null || identidad.usuario().isBlank()) {
                throw indisponible();
            }
            return identidad;
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 401 || error.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "El directorio rechazó el acceso.");
            }
            throw indisponible();
        } catch (RestClientException | GeneralSecurityException error) {
            throw indisponible();
        }
    }

    private String cifrar(String valor) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, llave, vector);
        return Base64.getEncoder().encodeToString(cipher.doFinal(valor.getBytes(StandardCharsets.UTF_8)))
                .replace('+', '|').replace('/', '_').replace('=', '-');
    }

    private static RestClient clienteConLimites(RestClient.Builder builder) {
        HttpClient transporte = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory peticiones = new JdkClientHttpRequestFactory(transporte);
        peticiones.setReadTimeout(Duration.ofSeconds(8));
        return builder.requestFactory(peticiones).build();
    }

    private static ResponseStatusException indisponible() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No se pudo verificar el acceso corporativo.");
    }

    private record Solicitud(String usuario, String password) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Identidad(String usuario, String statusProcess, List<String> gruposAd) implements Principal {
        @Override
        public String getName() {
            return usuario;
        }
    }
}
