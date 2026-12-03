package com.finesa.reportes.cu09;

import com.ibm.as400.access.AS400JDBCDataSource;
import java.sql.SQLException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.Assert;

@Configuration(proxyBeanMethods = false)
@Profile("cu09-jdbc")
class Cu09JdbcConfiguration {
    @Bean
    AS400JDBCDataSource cu09DataSource(
            @Value("${cu09.jdbc.host}") String host,
            @Value("${cu09.jdbc.library}") String biblioteca,
            @Value("${cu09.jdbc.user}") String usuario,
            @Value("${cu09.jdbc.password}") String contraseña,
            @Value("${cu09.jdbc.secure}") boolean tls) throws SQLException {
        Assert.hasText(host, "Falta el servidor de IBM i de pruebas");
        Assert.hasText(usuario, "Falta el perfil JDBC de pruebas");
        Assert.hasText(contraseña, "Falta la credencial JDBC de pruebas");
        String bibliotecaSql = biblioteca.strip().toUpperCase(Locale.ROOT);
        Assert.isTrue(bibliotecaSql.matches("[A-Z][A-Z0-9_#$@]{0,9}"),
                "Se requiere una sola biblioteca IBM i para CU-09");

        AS400JDBCDataSource origen = new AS400JDBCDataSource();
        origen.setServerName(host.strip());
        origen.setLibraries(bibliotecaSql);
        origen.setNaming("sql");
        origen.setDateFormat("iso");
        origen.setSecure(tls);
        origen.setAccess("read only");
        origen.setPrompt(false);
        origen.setLoginTimeout(10);
        origen.setUser(usuario);
        origen.setPassword(contraseña.toCharArray());
        return origen;
    }
}
