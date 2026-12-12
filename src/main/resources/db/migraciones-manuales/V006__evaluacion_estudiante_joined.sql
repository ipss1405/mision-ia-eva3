-- Aplicar solo sobre una copia respaldada, después de verificar UUID, referencias y nulabilidad.
CREATE TABLE evaluacion_estudiante (
    id UUID NOT NULL PRIMARY KEY,
    tipo VARCHAR(16) NOT NULL,
    propietario_id BIGINT,
    fecha_inicio TIMESTAMP(6),
    fecha_fin TIMESTAMP(6),
    CONSTRAINT fk_evaluacion_propietario FOREIGN KEY (propietario_id) REFERENCES usuario (id),
    CONSTRAINT ck_evaluacion_tipo CHECK (tipo IN ('DIAGNOSTICO', 'PRACTICA')),
    CONSTRAINT ck_evaluacion_practica_datos CHECK (
        tipo <> 'PRACTICA' OR (propietario_id IS NOT NULL AND fecha_inicio IS NOT NULL)
    )
);

INSERT INTO evaluacion_estudiante (id, tipo, propietario_id, fecha_inicio, fecha_fin)
SELECT id, 'DIAGNOSTICO', propietario_id, fecha_inicio, fecha_fin FROM intento_diagnostico
UNION ALL
SELECT id, 'PRACTICA', propietario_id, fecha_inicio, fecha_fin FROM practica_fortalecimiento;

ALTER TABLE intento_diagnostico ADD CONSTRAINT fk_intento_evaluacion
    FOREIGN KEY (id) REFERENCES evaluacion_estudiante (id);
ALTER TABLE practica_fortalecimiento ADD CONSTRAINT fk_practica_evaluacion
    FOREIGN KEY (id) REFERENCES evaluacion_estudiante (id);

ALTER TABLE intento_diagnostico DROP COLUMN propietario_id, fecha_inicio, fecha_fin;
ALTER TABLE practica_fortalecimiento DROP COLUMN propietario_id, fecha_inicio, fecha_fin;

CREATE INDEX idx_evaluacion_historial ON evaluacion_estudiante (propietario_id, fecha_inicio, id);
