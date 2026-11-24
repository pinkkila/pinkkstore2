-- The catalog module's products. The store shows only active ones. A product is deactivated rather than deleted,
-- so orders can keep referring to it later.
CREATE TABLE product
(
    id          uuid PRIMARY KEY     DEFAULT uuidv7(),
    name        text        NOT NULL,
    description text        NOT NULL,
    -- Coins are whole numbers, never floating point
    price_coins bigint      NOT NULL CHECK (price_coins > 0),
    -- A path in the storefront, e.g. /products/ceramic-mug.webp (store-web serves the file from public/)
    image_url   text        NOT NULL,
    active      boolean     NOT NULL DEFAULT true,
    created_at  timestamptz NOT NULL DEFAULT now(),
    version     bigint      NOT NULL
);
