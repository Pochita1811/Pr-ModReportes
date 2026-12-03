package com.finesa.reportes.cu09.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class ClienteMicroAdTest {
    private static final String URL = "https://directorio.example.invalid/userinfo";
    private static final String CLAVE_FICTICIA = "1234567890abcdef";
    private static final String IV_FICTICIO = "abcdef1234567890";
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    private final ClienteMicroAd cliente = new ClienteMicroAd(builder.build(), URL, CLAVE_FICTICIA, IV_FICTICIO, false);

    @Test
    void adaptaAesYLasSustitucionesBase64DelMicroservicio() {
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(req -> {
                    JsonNode json = new ObjectMapper().readTree(((MockClientHttpRequest) req).getBodyAsString());
                    assertThat(decodificar(json.get("usuario").asText())).isEqualTo("cuenta ficticia");
                    assertThat(decodificar(json.get("password").asText())).isEqualTo("contraseña ficticia + / =");
                })
                .andRespond(withSuccess("{\"usuario\":\"cuenta ficticia\",\"grupo\":\"grupo falso\",\"statusProcess\":\"success\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(cliente.autenticar("cuenta ficticia", "contraseña ficticia + / =").gruposAd()).isNull();
        servidor.verify();
    }

    @Test
    void unErrorAmbiguoDelMicroservicioNoSeExponeComoCredencialInvalida() {
        servidor.expect(requestTo(URL)).andRespond(withServerError().body("detalle interno simulado"));
        assertThatThrownBy(() -> cliente.autenticar("cuenta ficticia", "secreto ficticio"))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                    assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(error.getMessage()).doesNotContain("detalle interno");
                });
        servidor.verify();
    }

    @Test
    void requiereHabilitacionExplicitaParaHttp() {
        assertThatThrownBy(() -> new ClienteMicroAd(builder.build(), "http://directorio.example.invalid/userinfo",
                CLAVE_FICTICIA, IV_FICTICIO, false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usaHttpContraUnMicroservicioFicticioCuandoEstaHabilitado() throws Exception {
        AtomicReference<String> cuerpo = new AtomicReference<>();
        HttpServer servicio = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servicio.createContext("/userinfo", intercambio -> {
            try (intercambio) {
                cuerpo.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] respuesta = "{\"usuario\":\"ficticio\",\"statusProcess\":\"success\"}"
                        .getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().set("Content-Type", "application/json");
                intercambio.sendResponseHeaders(200, respuesta.length);
                intercambio.getResponseBody().write(respuesta);
            }
        });
        servicio.start();
        try {
            String url = "http://127.0.0.1:" + servicio.getAddress().getPort() + "/userinfo";
            ClienteMicroAd clienteHttp = new ClienteMicroAd(RestClient.builder(), url, CLAVE_FICTICIA, IV_FICTICIO, true);
            assertThat(clienteHttp.autenticar("ficticio", "secreto de prueba").usuario()).isEqualTo("ficticio");
            JsonNode campos = new ObjectMapper().readTree(cuerpo.get());
            assertThat(decodificar(campos.get("usuario").asText())).isEqualTo("ficticio");
            assertThat(decodificar(campos.get("password").asText())).isEqualTo("secreto de prueba");
        } finally {
            servicio.stop(0);
        }
    }

    private static String decodificar(String valor) {
        try {
            byte[] bytes = Base64.getDecoder().decode(valor.replace('|', '+').replace('_', '/').replace('-', '='));
            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(CLAVE_FICTICIA.getBytes(StandardCharsets.UTF_8), "AES"),
                    new IvParameterSpec(IV_FICTICIO.getBytes(StandardCharsets.UTF_8)));
            return new String(cipher.doFinal(bytes), StandardCharsets.UTF_8);
        } catch (java.security.GeneralSecurityException error) {
            throw new AssertionError(error);
        }
    }
}
