CREATE TABLE category (
    id          uuid         PRIMARY KEY,
    name        varchar(60)  NOT NULL,
    slug        varchar(60)  NOT NULL,
    description varchar(300) NOT NULL DEFAULT ''
);

CREATE UNIQUE INDEX category_name_lower_uk ON category (lower(name));
CREATE UNIQUE INDEX category_slug_lower_uk ON category (lower(slug));
