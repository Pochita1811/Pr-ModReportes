package com.finesa.reportes.cu09.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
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

@SpringBootTest
@ActiveProfiles("cu09-microad")
@AutoConfigureMockMvc
class AccesoMicroAdTest {
    private static final String USUARIO = "usuario_ficticio";
    private static final String SECRETO = "contraseña de prueba";
    private static final String CUERPO = "{\"usuario\":\"usuario_ficticio\",\"password\":\"contraseña de prueba\"}";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @MockitoBean private ClienteMicroAd directorio;
    @MockitoBean private PermisosCu09 permisos;

    @BeforeEach
    void negarPermisosPorDefecto() {
        when(permisos.obtener(any())).thenReturn(new PermisosCu09.Derechos(false, false));
    }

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
    void aplicaLosPermisosRotaSesionYRevocaAccesoAlCerrar() throws Exception {
        when(directorio.autenticar(USUARIO, SECRETO)).thenReturn(
                new ClienteMicroAd.Identidad(USUARIO, "success", null));
        asignarPermisos(true, true);
        SolicitudSesion inicial = cargarSesion(null);
        String idAnterior = inicial.sesion().getId();
        mvc.perform(login(inicial)).andExpect(status().isNoContent());
        assertThat(inicial.sesion().getId()).isNotEqualTo(idAnterior);

        mvc.perform(get("/api/auth/session").session(inicial.sesion()))
                .andExpect(jsonPath("$.usuario").value(USUARIO))
                .andExpect(jsonPath("$.puedeConsultar").value(true))
                .andExpect(jsonPath("$.puedeExportar").value(true));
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
    void unaCuentaAdSinDerechosPuedeIniciarSesion() throws Exception {
        when(directorio.autenticar(USUARIO, SECRETO)).thenReturn(
                new ClienteMicroAd.Identidad(USUARIO, "success", null));
        SolicitudSesion sesion = cargarSesion(null);
        mvc.perform(login(sesion)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/session").session(sesion.sesion()))
                .andExpect(jsonPath("$.usuario").value(USUARIO))
                .andExpect(jsonPath("$.puedeConsultar").value(false));
        mvc.perform(get("/api/cu-09").session(sesion.sesion())).andExpect(status().isForbidden());
        mvc.perform(get("/api/cu-09/excel").session(sesion.sesion())).andExpect(status().isForbidden());
    }

    @Test
    void aplicaCambiosDePermisosSinCerrarLaSesion() throws Exception {
        when(directorio.autenticar(USUARIO, SECRETO)).thenReturn(new ClienteMicroAd.Identidad(USUARIO, "success", null));
        asignarPermisos(true, false);
        SolicitudSesion sesion = cargarSesion(null);
        mvc.perform(login(sesion)).andExpect(status().isNoContent());
        mvc.perform(get("/api/cu-09").session(sesion.sesion())).andExpect(status().isOk());
        mvc.perform(get("/api/cu-09/excel").session(sesion.sesion())).andExpect(status().isForbidden());

        asignarPermisos(false, true);
        mvc.perform(get("/api/cu-09").session(sesion.sesion())).andExpect(status().isForbidden());
        mvc.perform(get("/api/cu-09/excel").session(sesion.sesion())).andExpect(status().isOk());
    }

    private void asignarPermisos(boolean consultar, boolean exportar) {
        when(permisos.obtener(argThat(autenticacion -> autenticacion != null
                && autenticacion.getPrincipal() instanceof ClienteMicroAd.Identidad)))
                .thenReturn(new PermisosCu09.Derechos(consultar, exportar));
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
