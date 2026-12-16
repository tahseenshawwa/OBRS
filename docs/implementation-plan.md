# OBRS implementation plan

Build in this order. Each module pairs its named Controller and Model with Thymeleaf views and the shared JDBC Database.

|Module / class prefix|FR|UC|PostgreSQL tables|
|---|---|---|---|
|Account|01,02,10|01–03,14|users, sessions, addresses|
|Catalog|03,07,09|04,12,13|categories, authors, books, book_authors, book_variants, inventory|
|Cart|04,07|05|shopping_carts, cart_items|
|Checkout|05–07|06–09|shipping_methods, orders, order_items, order_addresses, payments, payment_events, inventory|
|Order|08,11|10,11,15,16|orders, shipments, payments, inventory|
|Report|12|17|orders, payments|

First initialize Phase 2 §4 and shared layout. Exercise each stage with PostgreSQL, then run browser journeys and record evidence. Use settlement date in UTC for inclusive reports (date basis unspecified). Reservations have no automatic release on timeout. Local sandbox only, no carrier integration.
