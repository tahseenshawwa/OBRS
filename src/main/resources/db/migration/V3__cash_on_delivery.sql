alter table orders drop constraint orders_status_check;
alter table orders add constraint orders_status_check check(status in
 ('confirmed','payment_pending','paid','processing','shipped','delivered','failed','cancelled'));
alter table payments add column collected_by bigint references users;
alter table payments add check (method <> 'Cash on delivery' or
 ((status='succeeded') = (collected_by is not null) and status in ('initiated','succeeded','cancelled')));
