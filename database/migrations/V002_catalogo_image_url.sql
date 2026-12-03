-- Hito 2. Solo agrega persistencia de la imagen; no inventa imágenes ni borra datos.
BEGIN;
ALTER TABLE public.videojuegos ADD COLUMN IF NOT EXISTS image_url varchar(2048);
COMMIT;
SELECT id, titulo, image_url FROM public.videojuegos ORDER BY id;
