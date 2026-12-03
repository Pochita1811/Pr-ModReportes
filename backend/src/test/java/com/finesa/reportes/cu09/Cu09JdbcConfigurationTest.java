package com.finesa.reportes.cu09;

import static org.assertj.core.api.Assertions.assertThat;

import com.ibm.as400.access.AS400JDBCDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class Cu09JdbcConfigurationTest {
    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Cu09JdbcConfiguration.class, Cu09JdbcProbe.class);

    @Test
    void mantieneElPilotoSinteticoSinOrigenJdbcPorDefecto() {
        contexto.run(app -> {
            assertThat(app).hasNotFailed().doesNotHaveBean(AS400JDBCDataSource.class);
            assertThat(app).doesNotHaveBean(Cu09JdbcProbe.class);
        });
    }

    @Test
    void replicaLaConfiguracionSinPuertoExplicitoYSinConexionAlIniciar() {
        conPerfil().withPropertyValues("CU09_DB_TLS=false").run(app -> {
            assertThat(app).hasNotFailed().hasSingleBean(AS400JDBCDataSource.class);
            AS400JDBCDataSource origen = app.getBean(AS400JDBCDataSource.class);
            assertThat(origen.getServerName()).isEqualTo("ibmi.example.invalid");
            assertThat(origen.getLibraries()).isEqualTo("FINESAAS");
            assertThat(origen.getNaming()).isEqualTo("sql");
            assertThat(origen.getAccess()).isEqualTo("read only");
            assertThat(origen.isSecure()).isFalse();
            assertThat(origen.getPortNumber()).isEqualTo(new AS400JDBCDataSource().getPortNumber());
            assertThat(app).doesNotHaveBean(Cu09JdbcProbe.class);
        });
    }

    @Test
    void mantieneTlsPorDefecto() {
        conPerfil().run(app -> assertThat(app.getBean(AS400JDBCDataSource.class).isSecure()).isTrue());
    }

    @Test
    void requiereLaCredencialExterna() {
        contexto.withPropertyValues("spring.profiles.active=cu09-jdbc", "CU09_DB_HOST=ibmi.example.invalid",
                "CU09_DB_USER=de_prueba", "CU09_DB_PASSWORD=").run(app -> {
            assertThat(app).hasFailed();
            assertThat(app.getStartupFailure()).hasStackTraceContaining("Falta la credencial JDBC de pruebas");
        });
    }

    private ApplicationContextRunner conPerfil() {
        return contexto.withPropertyValues("spring.profiles.active=cu09-jdbc",
                "CU09_DB_HOST=ibmi.example.invalid", "CU09_DB_USER=de_prueba", "CU09_DB_PASSWORD=valor_ficticio");
    }
}
