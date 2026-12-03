package com.finesa.reportes.cu09.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "cu09.microad.grupo=GRUPO_CU09_FICTICIO")
@ActiveProfiles("cu09-microad")
@AutoConfigureMockMvc
class AccesoMicroAdTest {
    private static final String USUARIO = "usuario_ficticio";
    private static final String SECRETO = "contraseña de prueba";
    private static final String CUERPO = "{\"usuario\":\"usuario_ficticio\",\"password\":\"contraseña de prueba\"}";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @MockitoBean private ClienteMicroAd directorio;

    @Test
    void protegeListadoYExcelSinSesion() throws Exception {
        mvc.perform(get("/api/cu-09")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/cu-09/excel")).andExpect(status().isUnauthorized());
        verifyNoInteractions(directorio);
    }

    @Test
    void rechazaLoginSinCsrfAntesDeLlamarAlDirectorio() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(directorio);
    }

    @Test
    void validaGrupoRotaSesionYRevocaAccesoAlCerrar() throws Exception {
        when(directorio.autenticar(USUARIO, SECRETO)).thenReturn(
                new ClienteMicroAd.Identidad(USUARIO, "GRUPO_CU09_FICTICIO", "success"));
        SolicitudSesion inicial = cargarSesion(null);
        String idAnterior = inicial.sesion().getId();
        mvc.perform(login(inicial)).andExpect(status().isNoContent());
        assertThat(inicial.sesion().getId()).isNotEqualTo(idAnterior);

        mvc.perform(get("/api/auth/session").session(inicial.sesion()))
                .andExpect(jsonPath("$.usuario").value(USUARIO));
        mvc.perform(get("/api/cu-09").session(inicial.sesion())).andExpect(jsonPath("$.total").value(6));
        mvc.perform(get("/api/cu-09/excel").session(inicial.sesion()))
                .andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"));

        SolicitudSesion autenticada = cargarSesion(inicial.sesion());
        mvc.perform(post("/api/auth/logout").session(autenticada.sesion())
                .header(autenticada.cabecera(), autenticada.token())).andExpect(status().isNoContent());
        assertThat(autenticada.sesion().isInvalid()).isTrue();
        mvc.perform(get("/api/cu-09/excel")).andExpect(status().isUnauthorized());
    }

    @Test
    void autenticarEnElDirectorioNoConcedePermisoAOtroGrupo() throws Exception {
        when(directorio.autenticar(USUARIO, SECRETO)).thenReturn(
                new ClienteMicroAd.Identidad(USUARIO, "OTRO_GRUPO_FICTICIO", "success"));
        SolicitudSesion sesion = cargarSesion(null);
        mvc.perform(login(sesion)).andExpect(status().isForbidden());
        mvc.perform(get("/api/cu-09/excel").session(sesion.sesion())).andExpect(status().isUnauthorized());
    }

    private SolicitudSesion cargarSesion(MockHttpSession anterior) throws Exception {
        MockHttpServletRequestBuilder peticion = get("/api/auth/session");
        if (anterior != null) peticion.session(anterior);
        MvcResult respuesta = mvc.perform(peticion).andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("microad")).andReturn();
        JsonNode estado = mapper.readTree(respuesta.getResponse().getContentAsByteArray());
        return new SolicitudSesion((MockHttpSession) respuesta.getRequest().getSession(false),
                estado.get("csrfHeader").asText(), estado.get("csrfToken").asText());
    }

    private MockHttpServletRequestBuilder login(SolicitudSesion sesion) {
        return post("/api/auth/login").session(sesion.sesion()).header(sesion.cabecera(), sesion.token())
                .contentType(MediaType.APPLICATION_JSON).content(CUERPO);
    }

    private record SolicitudSesion(MockHttpSession sesion, String cabecera, String token) {
    }
}
