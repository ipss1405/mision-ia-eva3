package cl.ipss.misionia.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import cl.ipss.misionia.dto.EvaluacionHistorial;
import cl.ipss.misionia.entity.EvaluacionEstudiante;

public interface EvaluacionEstudianteRepository extends Repository<EvaluacionEstudiante, UUID> {
    @Transactional(readOnly = true)
    @Query("""
            select new cl.ipss.misionia.dto.EvaluacionHistorial(e.id,
                case when type(e) = IntentoDiagnostico then 'DIAGNOSTICO' else 'PRACTICA' end,
                e.fechaInicio, e.fechaFin)
            from EvaluacionEstudiante e
            where e.propietario.id = :propietarioId
            order by e.fechaInicio desc nulls last, e.id desc
            """)
    List<EvaluacionHistorial> buscarHistorialPorPropietario(@Param("propietarioId") Long propietarioId);
}
