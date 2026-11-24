-- The initial catalog, inserted once in every environment, so the store has products before the CRM can manage
-- them. Later edits made through the CRM are never overwritten, because this migration never runs again.
--
-- The ids are fixed UUIDv7 values, so a product has the same id everywhere: in every developer's database, in tests
-- and in production. The images are in store-web's public/products/ under the same names.
INSERT INTO product (id, name, description, price_coins, image_url, version)
VALUES ('01a20ada-2c00-7f59-bda7-fb17062697e1', 'Ceramic Mug',
        'A 350 ml stoneware mug with a matte glaze. Dishwasher safe.', 25, '/products/ceramic-mug.webp', 0),
       ('01a20ada-2c01-7b2b-af36-aa452f463af5', 'Canvas Tote Bag',
        'A sturdy cotton canvas tote with long handles and an inside pocket.', 35, '/products/canvas-tote-bag.webp', 0),
       ('01a20ada-2c02-71c4-afdc-55f578ea9698', 'Dot Grid Notebook',
        'An A5 notebook with 160 dot grid pages and a lay-flat binding.', 20, '/products/dot-grid-notebook.webp', 0),
       ('01a20ada-2c03-737e-abdc-4f8e08cce432', 'Organic Cotton T-Shirt',
        'A soft, relaxed-fit t-shirt made from organic cotton.', 60, '/products/organic-cotton-t-shirt.webp', 0),
       ('01a20ada-2c04-74bf-bead-53863dadadc9', 'Merino Beanie',
        'A warm, rib-knit beanie in fine merino wool.', 45, '/products/merino-beanie.webp', 0),
       ('01a20ada-2c05-743e-99db-f0280e45f515', 'Insulated Water Bottle',
        'A 750 ml steel bottle that keeps drinks cold for 24 hours.', 50, '/products/insulated-water-bottle.webp', 0),
       ('01a20ada-2c06-770b-ba49-07c5e153572b', 'Potted Succulent',
        'A small, low-maintenance succulent in a terracotta pot.', 40, '/products/potted-succulent.webp', 0),
       ('01a20ada-2c07-77e6-8ef4-9226f9364ef7', 'Soy Wax Candle',
        'A hand-poured soy wax candle with a cedar scent. Burns for about 40 hours.', 30,
        '/products/soy-wax-candle.webp', 0),
       ('01a20ada-2c08-78e9-91e6-ea466060f8aa', 'Hooded Sweatshirt',
        'A heavyweight fleece hoodie with a kangaroo pocket.', 120, '/products/hooded-sweatshirt.webp', 0),
       ('01a20ada-2c09-77d5-9d55-dc53cedae1ac', 'Canvas Backpack',
        'A waxed canvas backpack with a padded laptop sleeve.', 150, '/products/canvas-backpack.webp', 0),
       ('01a20ada-2c0a-7763-921f-541993e79ae9', 'Enamel Pin Set',
        'A set of three enamel pins with butterfly clutches.', 15, '/products/enamel-pin-set.webp', 0),
       ('01a20ada-2c0b-7324-a80f-47220eac9bdb', 'Bluetooth Speaker',
        'A compact, water-resistant speaker with 12 hours of playtime.', 250, '/products/bluetooth-speaker.webp', 0);
