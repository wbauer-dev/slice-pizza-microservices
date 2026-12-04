-- Released migrations are never edited; new menu items arrive as a new migration.
insert into pizza (id, name, description, price_cents, toppings, tags, sort_order) values
('funghi',
 '{"de": "Funghi", "en": "Funghi"}',
 '{"de": "Tomatensauce, Mozzarella und reichlich Champignons.", "en": "Tomato sauce, mozzarella and plenty of mushrooms."}',
 1090, '{tomato,mozzarella,mushrooms}', '{vegetarian}', 25),

('capricciosa',
 '{"de": "Capricciosa", "en": "Capricciosa"}',
 '{"de": "Tomatensauce, Mozzarella, Kochschinken, Champignons, Artischocken und Oliven.", "en": "Tomato sauce, mozzarella, cooked ham, mushrooms, artichokes and olives."}',
 1390, '{tomato,mozzarella,ham,mushrooms,artichokes,olives}', '{}', 75);
