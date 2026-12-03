package com.finesa.reportes.cu09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class InventarioJdbcTest {
    @Test
    void usaLaMismaSeleccionParaContarPaginarYExportar() throws Exception {
        AS400JDBCDataSource origen = mock(AS400JDBCDataSource.class);
        Connection listado = mock(Connection.class);
        Connection exportacion = mock(Connection.class);
        when(origen.getLibraries()).thenReturn("PRUEBAS");
        when(origen.getConnection()).thenReturn(listado, exportacion);
        when(listado.isReadOnly()).thenReturn(true);
        when(exportacion.isReadOnly()).thenReturn(true);

        PreparedStatement contar = mock(PreparedStatement.class);
        PreparedStatement pagina = mock(PreparedStatement.class);
        PreparedStatement completa = mock(PreparedStatement.class);
        ResultSet total = mock(ResultSet.class);
        when(contar.executeQuery()).thenReturn(total);
        when(total.next()).thenReturn(true);
        when(total.getLong(1)).thenReturn(8L);
        when(pagina.executeQuery()).thenReturn(mock(ResultSet.class));
        when(completa.executeQuery()).thenReturn(mock(ResultSet.class));
        when(listado.prepareStatement(anyString())).thenReturn(contar, pagina);
        when(exportacion.prepareStatement(anyString())).thenReturn(completa);

        InventarioJdbc inventario = new InventarioJdbc(origen);
        LocalDate dia = LocalDate.of(2026, 6, 1);
        FiltrosPagares filtros = new FiltrosPagares("0000000101", " 702 ", dia, dia);
        assertThat(inventario.listar(filtros, 1, 5).total()).isEqualTo(8);
        inventario.consultar(filtros);

        ArgumentCaptor<String> sqlListado = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> sqlExportacion = ArgumentCaptor.forClass(String.class);
        verify(listado, org.mockito.Mockito.times(2)).prepareStatement(sqlListado.capture());
        verify(exportacion).prepareStatement(sqlExportacion.capture());
        String where = " WHERE 1 = 1 AND CREDITO = ? AND PRODUCTO = ? AND FECHA_DESEMBOLSO >= ? AND FECHA_DESEMBOLSO <= ?";
        assertThat(sqlListado.getAllValues().getFirst()).endsWith(where);
        assertThat(sqlListado.getAllValues().getLast())
                .isEqualTo(sqlExportacion.getValue() + " OFFSET 5 ROWS FETCH NEXT 5 ROWS ONLY");
        assertThat(sqlExportacion.getValue()).contains(where, "\"PRUEBAS\".SIIS27");
        for (PreparedStatement sentencia : new PreparedStatement[]{contar, pagina, completa}) {
            verify(sentencia).setObject(1, 101L);
            verify(sentencia).setObject(2, "702");
            verify(sentencia).setObject(3, Date.valueOf(dia));
            verify(sentencia).setObject(4, Date.valueOf(dia));
        }
        verify(listado).close();
        verify(exportacion).close();
    }

    @Test
    void rechazaLaConexionSiElControladorNoConfirmaSoloLectura() throws Exception {
        AS400JDBCDataSource origen = mock(AS400JDBCDataSource.class);
        Connection conexion = mock(Connection.class);
        when(origen.getConnection()).thenReturn(conexion);
        InventarioJdbc inventario = new InventarioJdbc(origen);

        assertThatThrownBy(() -> inventario.consultar(new FiltrosPagares(null, null, null, null)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
        verify(conexion, never()).prepareStatement(anyString());
        verify(conexion).close();
    }
}
