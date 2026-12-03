-- Portadas reales verificadas por descarga HTTP 200. No inserta ni borra videojuegos.
BEGIN;
UPDATE public.videojuegos AS v
SET image_url = 'https://ahyvwepvaergvxopyfjt.supabase.co/storage/v1/object/public/productos/' || m.archivo
FROM (VALUES
  ('The Legend of Zelda: Breath of the Wild', 'zelda.jpg'),
  ('Super Mario Odyssey', 'mario-odyssey.jpg'),
  ('God of War Ragnarök', 'god-of-war.jpg'),
  ('Marvel''s Spider-Man 2', 'spiderman-2.jpg'),
  ('Halo Infinite', 'halo-infinite.jpg'),
  ('Forza Horizon 5', 'forza-horizon-5.jpg'),
  ('Minecraft', 'minecraft.jpg'),
  ('Ori and the Will of the Wisps', 'ori.jpg'),
  ('Portal 2', 'portal-2.jpg'),
  ('Stardew Valley', 'stardew-valley.jpg'),
  ('Terraria', 'terraria.jpg')
) AS m(titulo, archivo)
WHERE lower(trim(v.titulo)) = lower(m.titulo)
  AND (v.image_url IS NULL OR trim(v.image_url) = '');
COMMIT;
SELECT id, titulo, image_url FROM public.videojuegos ORDER BY id;
