-- One database and one owner per service ("database per service" on a single Postgres instance).
-- Demo credentials only: user = password = service name.
CREATE USER catalog  WITH PASSWORD 'catalog';
CREATE USER orders   WITH PASSWORD 'orders';
CREATE USER payment  WITH PASSWORD 'payment';
CREATE USER kitchen  WITH PASSWORD 'kitchen';
CREATE USER delivery WITH PASSWORD 'delivery';
CREATE USER keycloak WITH PASSWORD 'keycloak';

CREATE DATABASE catalog  OWNER catalog;
CREATE DATABASE orders   OWNER orders;
CREATE DATABASE payment  OWNER payment;
CREATE DATABASE kitchen  OWNER kitchen;
CREATE DATABASE delivery OWNER delivery;
CREATE DATABASE keycloak OWNER keycloak;

-- No service may connect to another service's database.
REVOKE CONNECT ON DATABASE catalog, orders, payment, kitchen, delivery, keycloak FROM PUBLIC;
GRANT CONNECT ON DATABASE catalog  TO catalog;
GRANT CONNECT ON DATABASE orders   TO orders;
GRANT CONNECT ON DATABASE payment  TO payment;
GRANT CONNECT ON DATABASE kitchen  TO kitchen;
GRANT CONNECT ON DATABASE delivery TO delivery;
GRANT CONNECT ON DATABASE keycloak TO keycloak;
