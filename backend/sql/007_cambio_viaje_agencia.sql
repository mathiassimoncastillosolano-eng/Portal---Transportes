-- =====================================================================
-- 007 · Cambio de viajes desde el Sistema Empresarial + pagos de agencia
-- Estado: YA APLICADO en Supabase (verificado). No hace falta volver a
-- correrlo; si se corre otra vez no rompe nada (es idempotente).
--
-- Cambios:
--   1) postergacion.id_empleado  -> qué agente hizo el cambio (NULL = Portal)
--   2) metodo_pago               -> Efectivo, Yape, Tarjeta (cobro en ventanilla)
--      En Supabase quedaron: Tarjeta = 6, Yape = 7, Efectivo = 8
--      (en el código se buscan por NOMBRE, no por id)
--   3) auditoria_pago            -> historial de TODOS los intentos de pago
--      (aprobados y rechazados) de ventas del SE (HU-05) y de cambios de viaje
-- =====================================================================


-- ---------------------------------------------------------------------
-- BLOQUE 1 · Verificación previa (solo lectura)
-- En Supabase ejecutar cada SELECT por separado (solo muestra el último).
-- ---------------------------------------------------------------------
SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN ('empleado', 'metodo_pago', 'pasaje', 'postergacion', 'venta', 'auditoria_pago')
ORDER BY table_name;

SELECT id_metodo_pago, nombre_metodo, activo FROM public.metodo_pago ORDER BY id_metodo_pago;


-- ---------------------------------------------------------------------
-- BLOQUES 2 a 4 · Cambios (una sola transacción: si algo falla, no queda nada)
-- ---------------------------------------------------------------------
BEGIN;

-- BLOQUE 2: postergacion.id_empleado
-- Guarda qué agente hizo el cambio de viaje desde el Sistema Empresarial.
-- NULL = el cambio lo hizo el cliente desde el Portal.
ALTER TABLE public.postergacion
    ADD COLUMN IF NOT EXISTS id_empleado integer NULL
    REFERENCES public.empleado (id_empleado);

CREATE INDEX IF NOT EXISTS ix_postergacion_empleado ON public.postergacion (id_empleado);

-- BLOQUE 3: métodos de pago de agencia (se cobran en ventanilla, sin Culqi)
-- Solo se insertan si no existen (sin importar mayúsculas/espacios).
INSERT INTO public.metodo_pago (nombre_metodo, activo)
SELECT m.nombre, true
FROM (VALUES ('Efectivo'), ('Yape'), ('Tarjeta')) AS m(nombre)
WHERE NOT EXISTS (
    SELECT 1 FROM public.metodo_pago mp
    WHERE LOWER(TRIM(mp.nombre_metodo)) = LOWER(m.nombre)
);

-- BLOQUE 4: tabla auditoria_pago
--   concepto = 'VENTA'        -> pago de una venta del SE (HU-05)
--   concepto = 'CAMBIO_VIAJE' -> pago de la diferencia de un cambio de viaje
CREATE TABLE IF NOT EXISTS public.auditoria_pago (
    id_auditoria_pago  integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_venta           integer       NOT NULL REFERENCES public.venta (id_venta),
    concepto           varchar(20)   NOT NULL,
    id_pasaje          integer       NULL     REFERENCES public.pasaje (id_pasaje),
    id_postergacion    integer       NULL     REFERENCES public.postergacion (id_postergacion),
    id_metodo_pago     integer       NOT NULL REFERENCES public.metodo_pago (id_metodo_pago),
    monto              numeric(10,2) NOT NULL,
    resultado          varchar(20)   NOT NULL,
    numero_operacion   varchar(64)   NULL,
    clave_idempotencia varchar(64)   NOT NULL,
    id_empleado        integer       NOT NULL REFERENCES public.empleado (id_empleado),
    fecha_intento      timestamp     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_auditoria_pago_concepto  CHECK (concepto IN ('VENTA', 'CAMBIO_VIAJE')),
    CONSTRAINT ck_auditoria_pago_resultado CHECK (resultado IN ('APROBADO', 'RECHAZADO')),
    CONSTRAINT ck_auditoria_pago_monto     CHECK (monto > 0),
    -- Un pago de VENTA no apunta a un pasaje; un CAMBIO_VIAJE siempre dice qué pasaje.
    CONSTRAINT ck_auditoria_pago_pasaje CHECK (
        (concepto = 'VENTA'        AND id_pasaje IS NULL AND id_postergacion IS NULL)
     OR (concepto = 'CAMBIO_VIAJE' AND id_pasaje IS NOT NULL)
    ),
    -- Solo un intento APROBADO puede enlazarse a la postergación que generó.
    CONSTRAINT ck_auditoria_pago_postergacion CHECK (id_postergacion IS NULL OR resultado = 'APROBADO'),
    -- Mismo intento enviado dos veces (doble clic) = rechazado: sin cobros duplicados.
    CONSTRAINT uq_auditoria_pago_idempotencia UNIQUE (clave_idempotencia),
    -- Una postergación tiene como máximo un pago aprobado.
    CONSTRAINT uq_auditoria_pago_postergacion UNIQUE (id_postergacion)
);

-- Una venta solo puede tener UN pago APROBADO de concepto VENTA.
CREATE UNIQUE INDEX IF NOT EXISTS uq_auditoria_pago_venta_aprobada
    ON public.auditoria_pago (id_venta)
    WHERE concepto = 'VENTA' AND resultado = 'APROBADO';

CREATE INDEX IF NOT EXISTS ix_auditoria_pago_venta  ON public.auditoria_pago (id_venta);
CREATE INDEX IF NOT EXISTS ix_auditoria_pago_pasaje ON public.auditoria_pago (id_pasaje);

ALTER TABLE public.auditoria_pago ENABLE ROW LEVEL SECURITY;

COMMIT;


-- ---------------------------------------------------------------------
-- BLOQUE 5 · Verificación final (solo lectura, cada SELECT por separado)
-- ---------------------------------------------------------------------
SELECT column_name, data_type, is_nullable
FROM information_schema.columns
WHERE table_schema = 'public' AND table_name = 'postergacion' AND column_name = 'id_empleado';

SELECT id_metodo_pago, nombre_metodo, activo FROM public.metodo_pago ORDER BY id_metodo_pago;

SELECT column_name, data_type, is_nullable
FROM information_schema.columns
WHERE table_schema = 'public' AND table_name = 'auditoria_pago'
ORDER BY ordinal_position;
