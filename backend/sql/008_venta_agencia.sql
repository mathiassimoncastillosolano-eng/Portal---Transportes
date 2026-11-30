-- 008 · Venta en agencia (HU-05): columnas nuevas en venta. Idempotente.
BEGIN;

-- De dónde salió la venta. Las ventas existentes del Portal quedan como 'PORTAL'.
ALTER TABLE public.venta ADD COLUMN IF NOT EXISTS canal varchar(10) NOT NULL DEFAULT 'PORTAL';
-- Quién vendió (NULL = Portal).
ALTER TABLE public.venta ADD COLUMN IF NOT EXISTS id_empleado integer NULL REFERENCES public.empleado (id_empleado);
-- Evita ventas duplicadas si se confirma dos veces.
ALTER TABLE public.venta ADD COLUMN IF NOT EXISTS clave_idempotencia varchar(64) NULL;
-- Viaje y pasajeros de una venta PENDIENTE_PAGO: permiten reintentar tras un rechazo
-- (el rechazo libera los asientos y borra los pasajes, porque pasaje tiene UNIQUE(id_viaje_asiento)).
ALTER TABLE public.venta ADD COLUMN IF NOT EXISTS id_viaje bigint NULL REFERENCES public.viaje (id_viaje);
ALTER TABLE public.venta ADD COLUMN IF NOT EXISTS datos_pasajeros varchar(20000) NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_venta_canal') THEN
        ALTER TABLE public.venta ADD CONSTRAINT ck_venta_canal CHECK (canal IN ('PORTAL', 'SE'));
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_venta_clave_idempotencia
    ON public.venta (clave_idempotencia) WHERE clave_idempotencia IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_venta_empleado ON public.venta (id_empleado);

COMMIT;

-- Verificación (solo lectura)
SELECT column_name, data_type, is_nullable FROM information_schema.columns
WHERE table_schema = 'public' AND table_name = 'venta' ORDER BY ordinal_position;