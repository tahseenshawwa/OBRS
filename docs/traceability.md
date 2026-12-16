# Requirements to code and verification

Each class prefix refers to the Controller and Model in src/main/java/obrs. Template names are relative to src/main/resources/templates. Automated names refer to src/test/java/obrs/StoreTest.java. Manual IDs refer to manual-test-cases.md.

|FR|UC|Classes|Routes|Views|Verification|
|---|---|---|---|---|---|
|01|01,02|Account, Access, MailGateway|/auth/register, /auth/login, /auth/logout, /auth/reset/request, /auth/reset|auth|M01, accountAndAuthorization|
|02|03|Account|/profile, /addresses|profile, checkout|M02, staleQuoteAndOwnership|
|03|04|Catalog|/, /books, /books/{id}|home, books, book|M03, catalogCartAndConstraints|
|04|05|Cart|/cart, /cart/items|cart|M04, catalogCartAndConstraints|
|05|06,07|Checkout|/checkout, /checkout/quote, /checkout/confirm|checkout, quote|M05, staleQuoteAndOwnership, checkoutVerificationAndRefund|
|06|08,09|Checkout, PaymentGateway|/sandbox/{id}, /payments/events|order|M06, signedCallback, terminalFailureAndCancellation|
|07|05,07,08,09,13|Catalog, Cart, Checkout|/admin/inventory/{id}, /cart/items, /checkout/confirm, /payments/events|inventory, cart, order|M07, concurrentBuyers, catalogCartAndConstraints|
|08|10,11|Order|/orders, /orders/{id}, /orders/{id}/cancel, /admin/orders/{id}/authorize-cancel|orders, order|M08, checkoutVerificationAndRefund|
|09|12|Catalog|/admin/catalog, /admin/reference, /admin/variants|catalog|M09, catalogLifecycle|
|10|14|Account, Access|/admin/customers, /admin/customers/{id}/status|customers|M10, accountAndAuthorization|
|11|15,16|Order|/admin/orders, /admin/orders/{id}, /admin/orders/{id}/fulfillment, /admin/orders/{id}/tracking|orders, order|M11, fulfillmentAndSnapshots|
|12|17|Report|/admin, /admin/reports|admin, report|M12, checkoutVerificationAndRefund, fulfillmentAndSnapshots|

The shared layout includes navigation and CSRF fields. Database centralizes query helpers. PostgreSQL constraints and the listings projection are in db/migration/V1__schema.sql. SignedCallback marks the gateway-only route. Correlated application events use the request ID, action and internal ID.

FR-13–15 / UC18–20 map to ListingController, ListingModel, the sell and listings templates and StoreTest.consignmentLifecycle. See reader-sales.md for URLs, acceptance criteria and diagrams.

Cash extension M14 covers CheckoutModel.reserveAndCreateOrder, OrderModel.collectCash and POST /admin/orders/{id}/collect. See cashCancellation and cashCollectedAtDelivery.
