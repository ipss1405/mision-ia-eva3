package cl.ipss.misionia.config;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.boot.model.TypeContributor;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.engine.jdbc.spi.JdbcServices;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.SqlTypes;

/** Conserva el CLOB histórico de H2 y selecciona texto materializado en PostgreSQL. */
public final class TextoJsonJdbc implements TypeContributor {
    public static final int CODIGO = 62001;

    @Override
    public void contribute(TypeContributions contribuciones, ServiceRegistry servicios) {
        var tipos = contribuciones.getTypeConfiguration().getJdbcTypeRegistry();
        var dialecto = servicios.requireService(JdbcServices.class).getDialect();
        int codigo = dialecto instanceof H2Dialect ? SqlTypes.MATERIALIZED_CLOB : SqlTypes.LONG32VARCHAR;
        tipos.addDescriptor(CODIGO, tipos.getDescriptor(codigo));
    }
}
