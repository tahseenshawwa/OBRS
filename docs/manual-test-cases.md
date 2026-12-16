# Manual verification sheet

Use a fresh local demo, two customer sessions and a separate administrator session. Use fictional addresses and hide passwords. These are manual cases, awaiting a human run. Evidence paths in this table are proposed destinations. Existing automated evidence is listed separately in implementation-status.md.

|ID|FR / UC|Preconditions|Inputs and steps|Expected result|Actual result|Status|Evidence location|
|---|---|---|---|---|---|---|---|
|M01|01 / 01,02|Guest|Register reader@example.test, repeat uppercase, sign in, request reset, follow outbox link twice|Duplicate rejected, first reset works, second fails and prior session ends|Awaiting manual execution|NOT RUN|evidence/manual/M01|
|M02|02 / 03|Customer with address|Edit phone and city. As another customer submit the address ID for removal|Own edits saved, foreign removal denied|Awaiting manual execution|NOT RUN|evidence/manual/M02|
|M03|03 / 04|Seed catalog|Search Atlas, filter used, sort low, clear and page forward. Search zzmissing|Matching variant, next results and empty state|Awaiting manual execution|NOT RUN|evidence/manual/M03|
|M04|04,07 / 05|Customer|Add one copy, set two, attempt 999, reload, remove|Live subtotal, excess rejected, valid quantity persists until removed|Awaiting manual execution|NOT RUN|evidence/manual/M04|
|M05|05 / 06,07|Valid cart|Select owned addresses and Express, review, repeat same confirm request|One pending order with two snapshots, correct fee and a single hold|Awaiting manual execution|NOT RUN|evidence/manual/M05|
|M06|06,07 / 08,09|Pending order|Use a test harness to issue signed timeout and failure events. Replay a signed failure and submit a modified event in a test harness|Timeout holds stock, failure releases once, tampering rejected|Awaiting manual execution|NOT RUN|evidence/manual/M06|
|M07|07 / 13,07|Two customers, one copy|Confirm both carts concurrently. Try reducing on hand below reservation and inserting negative stock in disposable schema|One order wins. Invalid inventory rejected|Awaiting manual execution|NOT RUN|evidence/manual/M07|
|M08|08 / 10,11|Paid order|Try viewing as another customer. Request cancellation as owner and authorize with unique REF-100. Repeat|Foreign view denied, one refund record and one restock|Awaiting manual execution|NOT RUN|evidence/manual/M08|
|M09|09 / 12|Administrator|Add author, category and title 9780306406157, add SKU DEMO-USED twice, set stock then deactivate|One SKU accepted, inactive listing hidden, historical orders unchanged|Awaiting manual execution|NOT RUN|evidence/manual/M09|
|M10|10 / 14|Signed-in customer|Suspend from Customers, refresh customer profile, attempt sign in, reactivate and retry|Existing access revoked, new sign in only after reactivation|Awaiting manual execution|NOT RUN|evidence/manual/M10|
|M11|11 / 15,16|Paid order|Process, ship with carrier Demo and tracking DEMO-101, edit tracking and mark delivered|One shipment, customer sees latest tracking, late cancellation unavailable|Awaiting manual execution|NOT RUN|evidence/manual/M11|
|M12|12 / 17|One delivered EGP 130 and one cancelled EGP 140 order|Run report for settlement date, empty dates and reversed interval. Try as customer|One eligible order totaling EGP 130, zero for empty range, invalid range and customer access rejected|Awaiting manual execution|NOT RUN|evidence/manual/M12|
|M13|13–15 / 18–20|Two customers plus admin|Submit a book with photo, approve, buy from second account, check My listings|One published copy becomes sold and cannot be purchased again|Awaiting manual execution|NOT RUN|evidence/manual/M13|
|M14|05–08,11,12 / 06–11,16,17|Customer and admin|Choose cash, place order, process, ship, confirm collection and delivery|Stock held until delivery, revenue recorded once|Awaiting manual execution|NOT RUN|evidence/manual/M14|

## Recording checklist

- Show date, running local URL and desktop/mobile widths. Keep credentials and reset tokens off screen.
- Record guest discovery, registration, cart validation, checkout quote, cash collection, verified settlement and inventory counts.
- Show customer order tracking, admin processing, shipment and delivery, then a separate cancellation with test refund evidence.
- Show customer suspension, a rejected action and the sales total. Record actual results against the manual IDs.
- Save the recording privately and review it for personal or sensitive data before submission.
