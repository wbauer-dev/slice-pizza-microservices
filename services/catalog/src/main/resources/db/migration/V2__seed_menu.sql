-- Demo menu. Topping vocabulary (shared with the frontend illustration and the kitchen stock):
-- sauces: tomato, cream | cheese: mozzarella, gorgonzola, parmesan
-- meat/fish: salami, spicy-salami, ham, prosciutto, tuna
-- vegetables: basil, mushrooms, olives, onions, peppers, chili, rucola, artichokes, pineapple, cherry-tomatoes
insert into pizza (id, name, description, price_cents, toppings, tags, sort_order) values
('margherita',
 '{"de": "Margherita", "en": "Margherita"}',
 '{"de": "Tomatensauce, Mozzarella und frisches Basilikum – der Klassiker.", "en": "Tomato sauce, mozzarella and fresh basil – the classic."}',
 950, '{tomato,mozzarella,basil}', '{vegetarian}', 10),

('salami',
 '{"de": "Salami", "en": "Salami"}',
 '{"de": "Tomatensauce, Mozzarella und reichlich Salami.", "en": "Tomato sauce, mozzarella and plenty of salami."}',
 1150, '{tomato,mozzarella,salami}', '{}', 20),

('prosciutto-funghi',
 '{"de": "Prosciutto e Funghi", "en": "Prosciutto e Funghi"}',
 '{"de": "Tomatensauce, Mozzarella, Kochschinken und Champignons.", "en": "Tomato sauce, mozzarella, cooked ham and mushrooms."}',
 1250, '{tomato,mozzarella,ham,mushrooms}', '{}', 30),

('diavola',
 '{"de": "Diavola", "en": "Diavola"}',
 '{"de": "Tomatensauce, Mozzarella, scharfe Salami und frische Chili.", "en": "Tomato sauce, mozzarella, spicy salami and fresh chili."}',
 1290, '{tomato,mozzarella,spicy-salami,chili}', '{spicy}', 40),

('quattro-formaggi',
 '{"de": "Quattro Formaggi", "en": "Quattro Formaggi"}',
 '{"de": "Weiße Pizza mit Sahne, Mozzarella, Gorgonzola und Parmesan.", "en": "White pizza with cream, mozzarella, gorgonzola and parmesan."}',
 1350, '{cream,mozzarella,gorgonzola,parmesan}', '{vegetarian}', 50),

('ortolana',
 '{"de": "Ortolana", "en": "Ortolana"}',
 '{"de": "Tomatensauce, Mozzarella, Paprika, Champignons, Oliven und rote Zwiebeln.", "en": "Tomato sauce, mozzarella, peppers, mushrooms, olives and red onions."}',
 1250, '{tomato,mozzarella,peppers,mushrooms,olives,onions}', '{vegetarian}', 60),

('tonno',
 '{"de": "Tonno", "en": "Tonno"}',
 '{"de": "Tomatensauce, Mozzarella, Thunfisch und rote Zwiebeln.", "en": "Tomato sauce, mozzarella, tuna and red onions."}',
 1290, '{tomato,mozzarella,tuna,onions}', '{}', 70),

('crudo-rucola',
 '{"de": "Crudo e Rucola", "en": "Crudo e Rucola"}',
 '{"de": "Tomatensauce, Mozzarella, Prosciutto crudo, Rucola und Parmesan.", "en": "Tomato sauce, mozzarella, prosciutto crudo, rocket and parmesan."}',
 1490, '{tomato,mozzarella,prosciutto,rucola,parmesan}', '{}', 80),

('vegana',
 '{"de": "Vegana", "en": "Vegana"}',
 '{"de": "Tomatensauce, Kirschtomaten, Paprika, Artischocken, Oliven und Rucola – ohne Käse.", "en": "Tomato sauce, cherry tomatoes, peppers, artichokes, olives and rocket – no cheese."}',
 1190, '{tomato,cherry-tomatoes,peppers,artichokes,olives,rucola}', '{vegan,vegetarian}', 90),

('hawaii',
 '{"de": "Hawaii", "en": "Hawaii"}',
 '{"de": "Für Mutige: Tomatensauce, Mozzarella, Schinken und Ananas.", "en": "For the brave: tomato sauce, mozzarella, ham and pineapple."}',
 1190, '{tomato,mozzarella,ham,pineapple}', '{}', 100);
