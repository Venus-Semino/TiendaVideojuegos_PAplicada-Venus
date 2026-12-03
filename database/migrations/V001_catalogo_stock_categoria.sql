-- Hito 1: migración y catálogo comercial mínimo. Ejecutar UNA VEZ por base;
-- también es repetible: no duplica títulos y no modifica precios existentes.
-- Precios de referencia regulares de Steam México consultados el 2026-11-24.
-- Fuentes: https://store.steampowered.com/api/appdetails?appids=620,413150,105600,367520,646570,588650,1145360,433340,427520,250900&cc=mx&filters=price_overview
-- Stock inicial 0 = no hay inventario registrado; no se inventan existencias.
-- Categorías desconocidas de los registros previos quedan «Sin clasificar».
BEGIN;
SET LOCAL search_path = public;
LOCK TABLE videojuegos, consolas IN SHARE ROW EXCLUSIVE MODE;
ALTER TABLE videojuegos ADD COLUMN IF NOT EXISTS stock integer DEFAULT 0;
ALTER TABLE videojuegos ADD COLUMN IF NOT EXISTS categoria varchar(120) DEFAULT 'Sin clasificar';
UPDATE videojuegos SET stock = 0 WHERE stock IS NULL;
UPDATE videojuegos SET categoria = 'Sin clasificar' WHERE categoria IS NULL OR trim(categoria) = '';
ALTER TABLE videojuegos ALTER COLUMN stock SET DEFAULT 0;
ALTER TABLE videojuegos ALTER COLUMN stock SET NOT NULL;
ALTER TABLE videojuegos ALTER COLUMN categoria SET DEFAULT 'Sin clasificar';
ALTER TABLE videojuegos ALTER COLUMN categoria SET NOT NULL;
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'videojuegos_stock_no_negativo' AND conrelid = 'videojuegos'::regclass) THEN
        ALTER TABLE videojuegos ADD CONSTRAINT videojuegos_stock_no_negativo CHECK (stock >= 0);
    END IF;
END $$;
DO $$
DECLARE
    game record;
    pc_id integer;
    seq text;
BEGIN
    IF (SELECT count(DISTINCT lower(trim(titulo))) FROM videojuegos) >= 10 THEN
        RETURN;
    END IF;
    -- Avoid collisions if the team's earlier inserts used explicit IDs.
    FOREACH seq IN ARRAY ARRAY[pg_get_serial_sequence('videojuegos', 'id'), pg_get_serial_sequence('consolas', 'id')] LOOP
        IF seq IS NOT NULL THEN
            IF seq = pg_get_serial_sequence('videojuegos', 'id') THEN
                PERFORM setval(seq, GREATEST(COALESCE((SELECT max(id) FROM videojuegos), 0), COALESCE(pg_sequence_last_value(seq::regclass), 0)) + 1, false);
            ELSE
                PERFORM setval(seq, GREATEST(COALESCE((SELECT max(id) FROM consolas), 0), COALESCE(pg_sequence_last_value(seq::regclass), 0)) + 1, false);
            END IF;
        END IF;
    END LOOP;
    SELECT id INTO pc_id FROM consolas WHERE lower(trim(nombre)) IN ('pc', 'windows', 'steam') ORDER BY id LIMIT 1;
    IF pc_id IS NULL THEN
        INSERT INTO consolas(nombre, marca) VALUES ('PC', 'Varios fabricantes') RETURNING id INTO pc_id;
    END IF;
    FOR game IN SELECT * FROM (VALUES
        ('Portal 2', 129.99, 'Puzles'),
        ('Stardew Valley', 149.99, 'Simulación'),
        ('Terraria', 123.99, 'Aventura'),
        ('Hollow Knight', 178.99, 'Metroidvania'),
        ('Slay the Spire', 290.00, 'Cartas'),
        ('Dead Cells', 233.99, 'Roguelike'),
        ('Hades', 282.99, 'Roguelike'),
        ('Slime Rancher', 229.00, 'Simulación'),
        ('Factorio', 400.00, 'Estrategia'),
        ('The Binding of Isaac: Rebirth', 149.99, 'Roguelike')
    ) AS catalogo(titulo, precio, categoria) LOOP
        EXIT WHEN (SELECT count(DISTINCT lower(trim(titulo))) FROM videojuegos) >= 10;
        IF NOT EXISTS (SELECT 1 FROM videojuegos WHERE lower(trim(titulo)) = lower(game.titulo)) THEN
            INSERT INTO videojuegos(titulo, precio, consola_id, stock, categoria)
            VALUES (game.titulo, game.precio, pc_id, 0, game.categoria);
        END IF;
    END LOOP;
    IF (SELECT count(DISTINCT lower(trim(titulo))) FROM videojuegos) < 10 THEN
        RAISE EXCEPTION 'No se alcanzaron diez títulos distintos. Se revierte la migración.';
    END IF;
END $$;
COMMIT;
SELECT count(*) AS registros, count(DISTINCT lower(trim(titulo))) AS titulos_distintos FROM videojuegos;
SELECT id, titulo, precio, stock, categoria FROM videojuegos ORDER BY id;
