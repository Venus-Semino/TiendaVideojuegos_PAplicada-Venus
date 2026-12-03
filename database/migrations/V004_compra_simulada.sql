-- Ejecutar como propietario de las tablas. No contiene productos ni identidades.
BEGIN;
ALTER TABLE compras ADD COLUMN IF NOT EXISTS firebase_uid varchar(128);
ALTER TABLE compras ADD COLUMN IF NOT EXISTS request_key uuid;
ALTER TABLE compras ADD COLUMN IF NOT EXISTS request_fingerprint varchar(64);
ALTER TABLE compras ADD COLUMN IF NOT EXISTS total numeric(16,2);
-- Las compras Firebase se vinculan por UID; el FK de clientes históricos permanece.
ALTER TABLE compras ALTER COLUMN id_cliente DROP NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS compras_firebase_request_unique ON compras(firebase_uid, request_key);
ALTER TABLE compras_videojuegos ADD COLUMN IF NOT EXISTS precio_unitario numeric(10,2);
-- El esquema original permite CASCADE sobre el videojuego: proteger sus líneas históricas.
DO $$
DECLARE constraint_row record;
BEGIN
    FOR constraint_row IN
        SELECT conname FROM pg_constraint
        WHERE conrelid='compras_videojuegos'::regclass AND confrelid='videojuegos'::regclass AND contype='f'
          AND conkey=ARRAY[(SELECT attnum FROM pg_attribute WHERE attrelid='compras_videojuegos'::regclass AND attname='id_videojuego')]::smallint[]
          AND confdeltype <> 'r'
    LOOP
        EXECUTE format('ALTER TABLE compras_videojuegos DROP CONSTRAINT %I', constraint_row.conname);
    END LOOP;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='compras_videojuegos'::regclass
                   AND confrelid='videojuegos'::regclass AND contype='f' AND confdeltype='r') THEN
        ALTER TABLE compras_videojuegos ADD CONSTRAINT compras_videojuegos_videojuego_restrict_fk
            FOREIGN KEY(id_videojuego) REFERENCES videojuegos(id) ON DELETE RESTRICT;
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS compras_videojuegos_videojuego_idx ON compras_videojuegos(id_videojuego);
CREATE INDEX IF NOT EXISTS compras_videojuegos_compra_idx ON compras_videojuegos(id_compra);
COMMIT;
