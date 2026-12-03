package com.finesa.reportes.cu09;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

class Cu09JdbcProbeTest {
    private final AS400JDBCDataSource origen = mock(AS400JDBCDataSource.class);
    private final Connection conexion = mock(Connection.class);
    private final Cu09JdbcProbe prueba = new Cu09JdbcProbe(origen);

    @Test
    void consultaMetadatosSinConsumirFilasYCierraLaConexion() throws SQLException {
        when(origen.getLibraries()).thenReturn("FINESAAS");
        when(origen.getConnection()).thenReturn(conexion);
        when(conexion.isReadOnly()).thenReturn(true);
        PreparedStatement inventario = mock(PreparedStatement.class);
        PreparedStatement catalogo = mock(PreparedStatement.class);
        when(conexion.prepareStatement("SELECT L01NPR, L01NPO, L01FDE FROM \"FINESAAS\".SIIL01 WHERE 1 = 0"))
                .thenReturn(inventario);
        when(conexion.prepareStatement("SELECT S27CPA FROM \"FINESAAS\".SIIS27 WHERE 1 = 0"))
                .thenReturn(catalogo);
        ResultSet filasInventario = metadatos(inventario);
        ResultSet filasCatalogo = metadatos(catalogo);

        prueba.run(new DefaultApplicationArguments());

        verify(inventario).setQueryTimeout(10);
        verify(catalogo).setQueryTimeout(10);
        verify(filasInventario).getMetaData();
        verify(filasCatalogo).getMetaData();
        verify(filasInventario, never()).next();
        verify(filasCatalogo, never()).next();
        verify(conexion).close();
    }

    @Test
    void detieneLaConsultaSiElControladorNoConfirmaSoloLectura() throws SQLException {
        when(origen.getConnection()).thenReturn(conexion);
        assertThatThrownBy(() -> prueba.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("solo lectura");
        verify(conexion, never()).prepareStatement(anyString());
        verify(conexion).close();
    }

    @Test
    void evitaExponerElMensajeDelControlador() throws SQLException {
        when(origen.getConnection()).thenThrow(new SQLException("detalle privado del entorno", "08001"));
        assertThatThrownBy(() -> prueba.run(new DefaultApplicationArguments()))
                .hasMessage("Falló la verificación JDBC de CU-09 (SQLState 08001).")
                .hasNoCause();
    }

    private static ResultSet metadatos(PreparedStatement lectura) throws SQLException {
        ResultSet filas = mock(ResultSet.class);
        when(lectura.executeQuery()).thenReturn(filas);
        when(filas.getMetaData()).thenReturn(mock(ResultSetMetaData.class));
        return filas;
    }
}
