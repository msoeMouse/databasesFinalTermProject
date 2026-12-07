-- run finalProjectSetup first
INSERT INTO account (email, password) VALUES
('jak@msoe.edu', 'pbkdf2-sha256$600000$BguPxZpGaIm3ZWSUvnJy/w==$z4THkxPJAi1fqgNdBabF8zk/xy14X4h2GQyKYsBrxIE='),
('chip@msoe.edu', 'pbkdf2-sha256$600000$UoGTZ5PpbRPKe6BCFRQC+g==$7/vIwKRPoUjBzqclW8H41uKHNChXRrJPyfOIzUtHp3k=');
INSERT INTO account (email, password, isStaff) VALUES
('admin@msoe.edu', 'pbkdf2-sha256$600000$erZV+Xc+Z6QUFCifHlXWnA==$EdzOuVm5zPdymMFZrWztr4Jq7CVTDCNh6kwJKuF6ymI=', TRUE);

INSERT INTO menuitem VALUES (1, 'Water', 'Fountain Drink', 0), (2, 'Lemonade', 'Fountain Drink', 20),
(3, 'Soda', 'Fountain Drink', 60), (4, 'Hamburger', 'Angus Beef Patty between wheat buns', 250),
(5, 'Pepperoni Pizza', 'Slice of classic Italian cuisine', 120), (6, 'Pancakes', 'Slices of buttermilk wheat.', 80),
(7, 'Soy Milk', 'A dairy-free alternative to milk, it is instead made from soybeans', 60),
(8, 'Breakfast Bar', 'A complete breakfast in a condensed bar, minus the milk', 100);


INSERT INTO allergen (allergenType) VALUES ('Gluten'), ('Soy'), ('Dairy'), ('Nuts');


INSERT INTO mealPeriod VALUES ('Breakfast'), ('Lunch'), ('Dinner');


INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Pepperoni Pizza" AND a.allergenType = 'Dairy';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Pepperoni Pizza" AND a.allergenType = 'Gluten';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Hamburger" AND a.allergenType = 'Gluten';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Pancakes" AND a.allergenType = 'Gluten';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Soy Milk" AND a.allergenType = 'Soy';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Breakfast Bar" AND a.allergenType = 'Soy';

INSERT INTO menuItemAllergen
SELECT m.menuItemId, a.allergenId
FROM menuitem m
JOIN allergen a
WHERE m.itemName = "Breakfast Bar" AND a.allergenType = 'Gluten';


INSERT INTO cafeteriaMenuListing VALUES (1, "2026-11-17", "Lunch"),
(2, "2026-11-17", "Lunch");

INSERT INTO cafeteriaMenuListing VALUES (1, "2026-11-27", "Lunch"),
(2, "2026-11-27", "Lunch"), (4, "2026-11-27", "Dinner"), (5, "2026-11-27", "Lunch"), (6, "2026-11-27", "Breakfast"),
(7, "2026-11-27", "Dinner"), (8, "2026-11-27", "Breakfast");

INSERT INTO review (accountId, menuItem, menuDate, rating) VALUES (1, 4, "2026-11-27", 3), (2, 1, "2026-11-17", 4);