-- Keep store identifiers separate from international ISBNs.
create sequence obrs_reference;
alter table submissions alter column isbn13 drop not null,
  add column internal_code text unique default ('OB-' || nextval('obrs_reference')) not null;
alter table books alter column isbn13 drop not null,
  add column internal_code text unique default ('OB-' || nextval('obrs_reference')) not null;
alter table order_items alter column isbn_snapshot drop not null,
  add column internal_code_snapshot text,
  add constraint item_identifier check (num_nonnulls(isbn_snapshot,internal_code_snapshot)=1);

alter view listings rename to listing_details;
create view listings as
select l.*, b.internal_code from listing_details l join books b using(book_id);
