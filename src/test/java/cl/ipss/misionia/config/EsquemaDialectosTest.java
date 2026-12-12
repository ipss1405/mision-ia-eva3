package cl.ipss.misionia.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.mapping.Column;
import org.junit.jupiter.api.Test;

import cl.ipss.misionia.entity.ActividadFortalecimiento;
import cl.ipss.misionia.entity.EvaluacionEstudiante;
import cl.ipss.misionia.entity.IntentoDiagnostico;
import cl.ipss.misionia.entity.PracticaFortalecimiento;
import cl.ipss.misionia.entity.Usuario;

class EsquemaDialectosTest {
    @Test
    void mapeaElMismoTextoJavaComoClobEnH2YTextEnPostgreSql() {
        verificar(H2Dialect.class, "clob");
        verificar(PostgreSQLDialect.class, "text");
    }

    private static void verificar(Class<?> dialecto, String esperado) {
        var registro = new StandardServiceRegistryBuilder()
                .applySettings(Map.of("hibernate.dialect", dialecto.getName(),
                        "hibernate.boot.allow_jdbc_metadata_access", false)).build();
        try {
            var metadata = new MetadataSources(registro)
                    .addAnnotatedClasses(Usuario.class, EvaluacionEstudiante.class, IntentoDiagnostico.class,
                            PracticaFortalecimiento.class, ActividadFortalecimiento.class)
                    .getMetadataBuilder().applyPhysicalNamingStrategy(new PhysicalNamingStrategySnakeCaseImpl())
                    .build();
            for (var entrada : Map.of(IntentoDiagnostico.class, "desafios_json",
                    PracticaFortalecimiento.class, "actividades_json",
                    ActividadFortalecimiento.class, "ejercicio_json").entrySet()) {
                var tabla = metadata.getEntityBinding(entrada.getKey().getName()).getTable();
                String tipo = tabla.getColumn(new Column(entrada.getValue())).getSqlType(metadata);
                assertEquals(esperado, tipo);
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registro);
        }
    }
}
