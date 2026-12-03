package com.finesa.reportes.cu09.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class PermisosCu09Test {
    private final AS400JDBCDataSource origen = mock(AS400JDBCDataSource.class);
    private final Connection conexion = mock(Connection.class);
    private final PreparedStatement consulta = mock(PreparedStatement.class);
    private final ResultSet filas = mock(ResultSet.class);
    private PermisosCu09 permisos;

    @BeforeEach
    void configurar() throws SQLException {
        StaticListableBeanFactory origenes = new StaticListableBeanFactory();
        origenes.addBean("origen", origen);
        permisos = new PermisosCu09(origenes.getBeanProvider(AS400JDBCDataSource.class), "example.invalid");
        when(origen.getLibraries()).thenReturn("PRUEBAS");
        when(origen.getConnection()).thenReturn(conexion);
        when(conexion.isReadOnly()).thenReturn(true);
        when(conexion.prepareStatement(anyString())).thenReturn(consulta);
        when(consulta.executeQuery()).thenReturn(filas);
    }

    @Test
    void leeDerechosDirectosSinAplicarElGrupoPorDefectoSiFaltanMembresias() throws SQLException {
        when(filas.next()).thenReturn(true, false);
        when(filas.getString(1)).thenReturn("AS");

        assertThat(permisos.obtener(cuenta(null))).isEqualTo(new PermisosCu09.Derechos(true, false));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(conexion).prepareStatement(sql.capture());
        assertThat(sql.getValue()).contains("\"PRUEBAS\".\"REP_uggroups\"", "\"PRUEBAS\".\"REP_ugrights\"")
                .doesNotContain("GROUPID = -2", "FICTICIO");
        verify(consulta).setString(1, "FICTICIO@EXAMPLE.INVALID");
        verify(consulta).setString(2, "FICTICIO");
        verify(consulta).setString(3, "FINESAAS.SIILFVRECF");
    }

    @Test
    void combinaPermisosDeLosGruposRecibidosDelDirectorio() throws SQLException {
        when(filas.next()).thenReturn(true, true, false);
        when(filas.getString(1)).thenReturn("S", "P");

        assertThat(permisos.obtener(cuenta(List.of("Grupo uno", "Grupo dos"))))
                .isEqualTo(new PermisosCu09.Derechos(true, true));

        verify(consulta).setString(3, "GRUPO UNO");
        verify(consulta).setString(4, "GRUPO DOS");
        verify(consulta).setString(5, "FINESAAS.SIILFVRECF");
    }

    @Test
    void deniegaElReporteSiNoPuedeLeerLosDerechos() throws SQLException {
        when(conexion.isReadOnly()).thenReturn(false);

        assertThat(permisos.obtener(cuenta(null))).isEqualTo(new PermisosCu09.Derechos(false, false));

        verify(conexion, never()).prepareStatement(anyString());
        verify(conexion).close();
    }

    private static UsernamePasswordAuthenticationToken cuenta(List<String> grupos) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new ClienteMicroAd.Identidad("ficticio@example.invalid", "success", grupos), null, List.of());
    }
}
