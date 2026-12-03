--liquibase formatted sql
--changeset sapargo:041-vehicle-colors

CREATE TABLE vehicle_color_aliases (
                                       alias varchar(100) PRIMARY KEY,
                                       code varchar(20) NOT NULL
);

INSERT INTO vehicle_color_aliases (alias, code) VALUES
                                                    ('white', 'WHITE'),
                                                    ('белый', 'WHITE'),
                                                    ('белая', 'WHITE'),
                                                    ('белое', 'WHITE'),
                                                    ('ак', 'WHITE'),
                                                    ('ак түс', 'WHITE'),
                                                    ('ак түстүү', 'WHITE'),
                                                    ('black', 'BLACK'),
                                                    ('черный', 'BLACK'),
                                                    ('черная', 'BLACK'),
                                                    ('черное', 'BLACK'),
                                                    ('кара', 'BLACK'),
                                                    ('кара түс', 'BLACK'),
                                                    ('gray', 'GRAY'),
                                                    ('grey', 'GRAY'),
                                                    ('серый', 'GRAY'),
                                                    ('серая', 'GRAY'),
                                                    ('серое', 'GRAY'),
                                                    ('боз', 'GRAY'),
                                                    ('сур', 'GRAY'),
                                                    ('silver', 'SILVER'),
                                                    ('серебристый', 'SILVER'),
                                                    ('серебристая', 'SILVER'),
                                                    ('серебряный', 'SILVER'),
                                                    ('серебро', 'SILVER'),
                                                    ('күмүш', 'SILVER'),
                                                    ('күмүш түс', 'SILVER'),
                                                    ('күмүш түстүү', 'SILVER'),
                                                    ('red', 'RED'),
                                                    ('красный', 'RED'),
                                                    ('красная', 'RED'),
                                                    ('красное', 'RED'),
                                                    ('кызыл', 'RED'),
                                                    ('blue', 'BLUE'),
                                                    ('синий', 'BLUE'),
                                                    ('синяя', 'BLUE'),
                                                    ('синее', 'BLUE'),
                                                    ('көк', 'BLUE'),
                                                    ('light_blue', 'LIGHT_BLUE'),
                                                    ('light blue', 'LIGHT_BLUE'),
                                                    ('lightblue', 'LIGHT_BLUE'),
                                                    ('голубой', 'LIGHT_BLUE'),
                                                    ('голубая', 'LIGHT_BLUE'),
                                                    ('голубое', 'LIGHT_BLUE'),
                                                    ('ачык көк', 'LIGHT_BLUE'),
                                                    ('green', 'GREEN'),
                                                    ('зеленый', 'GREEN'),
                                                    ('зеленая', 'GREEN'),
                                                    ('зеленое', 'GREEN'),
                                                    ('жашыл', 'GREEN'),
                                                    ('beige', 'BEIGE'),
                                                    ('бежевый', 'BEIGE'),
                                                    ('бежевая', 'BEIGE'),
                                                    ('бежевое', 'BEIGE'),
                                                    ('беж', 'BEIGE'),
                                                    ('brown', 'BROWN'),
                                                    ('коричневый', 'BROWN'),
                                                    ('коричневая', 'BROWN'),
                                                    ('коричневое', 'BROWN'),
                                                    ('күрөң', 'BROWN'),
                                                    ('yellow', 'YELLOW'),
                                                    ('желтый', 'YELLOW'),
                                                    ('желтая', 'YELLOW'),
                                                    ('желтое', 'YELLOW'),
                                                    ('сары', 'YELLOW'),
                                                    ('orange', 'ORANGE'),
                                                    ('оранжевый', 'ORANGE'),
                                                    ('оранжевая', 'ORANGE'),
                                                    ('оранжевое', 'ORANGE'),
                                                    ('кызгылт сары', 'ORANGE'),
                                                    ('purple', 'PURPLE'),
                                                    ('violet', 'PURPLE'),
                                                    ('фиолетовый', 'PURPLE'),
                                                    ('фиолетовая', 'PURPLE'),
                                                    ('фиолетовое', 'PURPLE'),
                                                    ('кызгылт көк', 'PURPLE'),
                                                    ('burgundy', 'BURGUNDY'),
                                                    ('maroon', 'BURGUNDY'),
                                                    ('бордовый', 'BURGUNDY'),
                                                    ('бордовая', 'BURGUNDY'),
                                                    ('бордовое', 'BURGUNDY'),
                                                    ('бордо', 'BURGUNDY'),
                                                    ('вишневый', 'BURGUNDY'),
                                                    ('вишневая', 'BURGUNDY'),
                                                    ('gold', 'GOLD'),
                                                    ('golden', 'GOLD'),
                                                    ('золотистый', 'GOLD'),
                                                    ('золотистая', 'GOLD'),
                                                    ('золотой', 'GOLD'),
                                                    ('золотая', 'GOLD'),
                                                    ('алтын', 'GOLD'),
                                                    ('алтын түс', 'GOLD'),
                                                    ('алтын түстүү', 'GOLD');

UPDATE vehicles SET color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(vehicles.color)), 'ё', 'е') = a.alias;

UPDATE trips SET agreed_vehicle_color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(trips.agreed_vehicle_color)), 'ё', 'е') = a.alias;

UPDATE cargo_offers SET agreed_vehicle_color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(cargo_offers.agreed_vehicle_color)), 'ё', 'е') = a.alias;

UPDATE parcel_offers SET agreed_vehicle_color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(parcel_offers.agreed_vehicle_color)), 'ё', 'е') = a.alias;

UPDATE ride_offers SET agreed_vehicle_color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(ride_offers.agreed_vehicle_color)), 'ё', 'е') = a.alias;

UPDATE free_transports SET agreed_vehicle_color = a.code
    FROM vehicle_color_aliases a
WHERE replace(lower(btrim(free_transports.agreed_vehicle_color)), 'ё', 'е') = a.alias;

DROP TABLE vehicle_color_aliases;
