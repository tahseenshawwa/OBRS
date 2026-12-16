# Reader book sales · scope extension

The original Phase 1 single-merchant scope is preserved in the supplied references. This user-requested extension adds consignment intake. OBRS still handles checkout and fulfillment. The seller is a Customer, with no new admin privileges. No money moves between users. There are no payouts, direct buyer messages or seller access to buyer records.

## Additional requirements and use cases

|ID|Actor and flow|Acceptance|
|---|---|---|
|FR-13 / UC18|Customer submits one used book through /sell with optional ISBN-13, title, author, category, description, notes, EGP price and optional photo|Pending submissions are private. JPEG and PNG images up to 3 MB and 12 MP are decoded and re-encoded. One pending copy per seller and supplied ISBN. With no ISBN, a new OB- code follows the copy through approval and checkout.|
|FR-14 / UC19|Admin reviews /admin/listings and approves or rejects with reason|Approval creates exactly one independent used variant with stock one. The store uses existing metadata when the ISBN is known. Rejection creates no inventory.|
|FR-15 / UC20|Customer opens /listings, checks state or withdraws an unsold, unreserved copy|Only owners can withdraw. A seller cannot add their own copy. Holds show reserved, settlement shows sold and a verified release or authorized refund restores availability.|

## ERD extension

```mermaid
erDiagram
 USERS ||--o{ SUBMISSIONS : sells
 USERS o|--o{ SUBMISSIONS : reviews
 CATEGORIES ||--o{ SUBMISSIONS : classifies
 SUBMISSIONS o|--o| BOOK_VARIANTS : publishes
 BOOKS ||--o{ BOOK_VARIANTS : contains
 BOOK_VARIANTS ||--|| INVENTORY : tracks
 BOOK_VARIANTS ||--o{ ORDER_ITEMS : identifies
```

Migration V2 adds the nineteenth business table and a unique nullable submission_id on book_variants. Store copies keep their original condition uniqueness through a partial index. Approved consignments use individual SKUs. Inventory for those SKUs is read-only in stock management. Availability and sale states come from the same inventory used at checkout.

## MVC and sequence

```mermaid
classDiagram
 User <|-- Customer
 User <|-- Administrator
 ListingController --> ListingModel
 ListingController --> CatalogModel
 ListingModel --> Submission
 ListingModel --> Database
 CartModel --> Database
 CheckoutModel --> Database
```

```mermaid
sequenceDiagram
 actor Seller
 participant Controller as ListingController
 participant Model as ListingModel
 participant DB as PostgreSQL
 actor Admin
 Seller->>Controller: POST /sell
 Controller->>Model: submit
 Model->>DB: Store pending copy
 Admin->>Controller: POST /admin/listings/{id}
 Controller->>Model: review
 Model->>DB: Lock pending submission
 alt approved
 Model->>DB: Link ISBN, create SKU and stock, commit
 else rejected
 Model->>DB: Save reason and commit
 end
 Seller->>Controller: GET /listings
 Controller->>Model: list by owner
 Model->>DB: Join inventory to show current state
```

## Verification

StoreTest.consignmentLifecycle checks an existing ISBN, authorization, double review, blocking self-purchase, inventory protection, reservation, payment, refund, withdrawal and rejection. The Edge run in evidence/reader-sale.txt used an isolated schema on port 18081. It exercised a new ISBN, image upload, approval, guest selection, registration, sign-in, checkout and the seller's sold state. The normal application stays on port 8080. Screenshots use the prefixes sell, review and sold.
