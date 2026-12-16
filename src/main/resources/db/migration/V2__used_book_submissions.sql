create table submissions (
 submission_id bigserial primary key,
 seller_id bigint not null references users,
 isbn13 char(13) not null check(isbn13 ~ '^[0-9]{13}$'),
 title varchar(250) not null,
 author_name varchar(150) not null,
 category_id bigint not null references categories,
 notes varchar(250) not null,
 description text not null,
 price numeric(12,2) not null check(price>0),
 photo bytea,
 status varchar(15) not null default 'pending' check(status in ('pending','approved','rejected','withdrawn')),
 submitted_at timestamptz not null default now(),
 reviewer_id bigint references users,
 reviewed_at timestamptz,
 reason varchar(250),
 check(status <> 'rejected' or reason is not null)
);
create index submission_owner on submissions(seller_id,submitted_at desc);
create unique index one_pending_copy on submissions(seller_id,isbn13) where status='pending';

-- Keep the store's unique new/used pair. A consigned copy has its own SKU and stock.
alter table book_variants add column submission_id bigint unique references submissions;
alter table book_variants drop constraint book_variants_book_id_condition_key;
create unique index store_condition on book_variants(book_id,condition) where submission_id is null;
alter table book_variants add check(submission_id is null or condition='used');

create or replace view listings as
select b.*,c.name as category,v.variant_id,v.sku,v.condition,v.condition_notes,v.unit_price,
 v.is_active as enabled,(b.is_active and c.is_active and v.is_active) as visible,
 i.on_hand_qty,i.reserved_qty,i.on_hand_qty-i.reserved_qty as available,
 (select string_agg(a.full_name, ', ' order by a.author_id) from book_authors ba join authors a using(author_id) where ba.book_id=b.book_id) as writer,
 s.submission_id,s.seller_id,s.photo is not null as has_photo,s.description as copy_description
from books b join categories c using(category_id) join book_variants v using(book_id)
join inventory i using(variant_id) left join submissions s using(submission_id);
