create table users (
  user_id bigserial primary key,
  email varchar(254) not null unique,
  password_hash text not null,
  password_reset_token_hash varchar(128),
  password_reset_expires_at timestamptz,
  full_name varchar(120) not null,
  phone varchar(30),
  role varchar(20) not null check(role in ('customer','admin')),
  status varchar(20) not null check(status in ('active','suspended')),
  created_at timestamptz default now() not null,
  check(email=lower(trim(email)))
);

create table sessions (
  session_token_hash text not null primary key,
  user_id bigint references users not null,
  created_at timestamptz default now() not null,
  expires_at timestamptz not null,
  check(expires_at>created_at)
);

create table addresses (
  address_id bigserial primary key,
  user_id bigint references users not null,
  recipient varchar(120) not null,
  line1 varchar(200) not null,
  line2 varchar(200),
  city varchar(100) not null,
  region varchar(100),
  postal_code varchar(30),
  country varchar(80) not null,
  phone varchar(30) not null,
  created_at timestamptz default now() not null
);

create table categories (
  category_id bigserial primary key,
  name varchar(100) not null unique,
  is_active boolean default true not null
);

create table authors (
  author_id bigserial primary key,
  full_name varchar(150) not null,
  biography text
);

create table books (
  book_id bigserial primary key,
  category_id bigint references categories not null,
  isbn13 char(13) not null unique,
  title varchar(250) not null,
  description text,
  publisher varchar(150),
  publication_year smallint,
  edition varchar(80),
  is_active boolean default true not null,
  created_at timestamptz default now() not null,
  check(isbn13 ~ '^[0-9]{13}$')
);

create table book_authors (
  book_id bigint references books not null,
  author_id bigint references authors not null,
  primary key(book_id,author_id)
);

create table book_variants (
  variant_id bigserial primary key,
  book_id bigint references books not null,
  sku varchar(64) not null unique,
  condition varchar(12) not null check(condition in ('new','used')),
  condition_notes varchar(250),
  unit_price numeric(12,2) not null check(unit_price>=0),
  is_active boolean default true not null,
  unique(book_id,condition)
);

create table inventory (
  variant_id bigint references book_variants not null primary key,
  on_hand_qty int not null,
  reserved_qty int not null,
  updated_at timestamptz default now() not null,
  check(reserved_qty between 0 and on_hand_qty)
);

create table shopping_carts (
  cart_id bigserial primary key,
  user_id bigint references users not null,
  status varchar(20) not null check(status in ('active','converted')),
  updated_at timestamptz default now() not null
);

create table cart_items (
  item_id bigserial primary key,
  cart_id bigint references shopping_carts not null,
  variant_id bigint references book_variants not null,
  quantity int not null check(quantity>0),
  unique(cart_id,variant_id)
);

create table shipping_methods (
  method_id bigserial primary key,
  name varchar(80) not null,
  fee numeric(12,2) not null check(fee>=0),
  estimated_days_min int not null,
  estimated_days_max int not null,
  is_active boolean default true not null,
  check(estimated_days_min between 0 and estimated_days_max)
);

create table orders (
  order_id bigserial primary key,
  user_id bigint references users not null,
  method_id bigint references shipping_methods not null,
  cancellation_authorized_by bigint references users,
  order_number varchar(40) not null unique,
  method_name_snapshot varchar(80) not null,
  status varchar(24) not null check(status in ('payment_pending','paid','processing','shipped','delivered','failed','cancelled')),
  subtotal numeric(12,2) not null check(subtotal>=0),
  shipping_fee numeric(12,2) not null check(shipping_fee>=0),
  total numeric(12,2) not null check(total>=0),
  currency char(3) not null check(currency='EGP'),
  reserved_until timestamptz,
  created_at timestamptz default now() not null,
  updated_at timestamptz default now() not null,
  checkout_request_key uuid not null unique,
  cancellation_requested_at timestamptz,
  cancelled_at timestamptz,
  refund_confirmation_ref varchar(160) unique,
  check(total=subtotal+shipping_fee), check((refund_confirmation_ref is null)=(cancellation_authorized_by is null))
);

create table order_addresses (
  address_id bigserial primary key,
  order_id bigint references orders not null,
  address_type varchar(10) not null check(address_type in ('shipping','billing')),
  recipient varchar(120) not null,
  line1 varchar(200) not null,
  line2 varchar(200),
  city varchar(100) not null,
  region varchar(100),
  postal_code varchar(30),
  country varchar(80) not null,
  phone varchar(30) not null,
  unique(order_id,address_type)
);

create table order_items (
  item_id bigserial primary key,
  order_id bigint references orders not null,
  variant_id bigint references book_variants not null,
  quantity int not null check(quantity>0),
  isbn_snapshot char(13) not null,
  title_snapshot varchar(250) not null,
  condition_snapshot varchar(12) not null check(condition_snapshot in ('new','used')),
  unit_price_snapshot numeric(12,2) not null check(unit_price_snapshot>=0),
  line_total numeric(12,2) not null check(line_total>=0),
  unique(order_id,variant_id), check(line_total=quantity*unit_price_snapshot)
);

create table payments (
  payment_id bigserial primary key,
  order_id bigint references orders not null,
  gateway_request_key uuid not null unique,
  gateway_transaction_ref varchar(150) unique,
  provider varchar(50) not null,
  method varchar(40) not null,
  amount numeric(12,2) not null check(amount>=0),
  currency char(3) not null check(currency='EGP'),
  status varchar(20) not null check(status in ('initiated','succeeded','failed','cancelled','needs_review')),
  created_at timestamptz default now() not null,
  settled_at timestamptz
);

create table payment_events (
  event_id bigserial primary key,
  payment_id bigint references payments not null,
  gateway_event_id varchar(160) not null unique,
  event_type varchar(60) not null,
  verified_at timestamptz default now() not null
);

create table shipments (
  shipment_id bigserial primary key,
  order_id bigint references orders not null unique,
  carrier varchar(80) not null,
  tracking_number varchar(120) unique,
  status varchar(20) not null check(status in ('ready','dispatched','delivered')),
  dispatched_at timestamptz,
  delivered_at timestamptz
);
create unique index active_cart on shopping_carts(user_id) where status='active';
create unique index successful_payment on payments(order_id) where status='succeeded';
create index history on orders(user_id,created_at desc);
create index sales on payments(settled_at);
create index session_owner on sessions(user_id);
create index address_owner on addresses(user_id);
create index book_category on books(category_id);
create index book_title on books(lower(title) text_pattern_ops);
create index payment_order on payments(order_id);
create index book_author on book_authors(author_id);

create view listings as
select b.*,c.name as category,v.variant_id,v.sku,v.condition,v.condition_notes,v.unit_price,
 v.is_active as enabled,(b.is_active and c.is_active and v.is_active) as visible,
 i.on_hand_qty,i.reserved_qty,i.on_hand_qty-i.reserved_qty as available,
 (select string_agg(a.full_name, ', ' order by a.author_id) from book_authors ba join authors a using(author_id) where ba.book_id=b.book_id) as writer
from books b join categories c using(category_id) join book_variants v using(book_id) join inventory i using(variant_id);

insert into shipping_methods(name,fee,estimated_days_min,estimated_days_max) values ('Standard delivery',30,3,5),('Express delivery',65,1,2);
