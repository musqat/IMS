-- =============================================================================
-- 데모 데이터 삭제 — 날짜가 밀린 시드를 다시 넣기 전에 실행
-- 데모 계정 다섯의 창고 · 품목 · 파트너 목록에 딸린 행 전부, 방문자 계정과 이어진 파트너십 · 공유 삭제
-- 데모 계정 행은 남김(ID가 그대로라 로그인 중인 세션 유지). 방문자 계정과 방문자 소유 창고 · 품목도 남김
-- =============================================================================

DROP TABLE IF EXISTS demo_users;
DROP TABLE IF EXISTS demo_warehouses;
DROP TABLE IF EXISTS demo_items;
CREATE TEMP TABLE demo_users AS
    SELECT id FROM users WHERE email IN ('a@ims.dev', 'b@ims.dev', 'c@ims.dev', 'd@ims.dev', 'e@ims.dev');
CREATE TEMP TABLE demo_warehouses AS
    SELECT id FROM warehouses WHERE owner_id IN (SELECT id FROM demo_users);
CREATE TEMP TABLE demo_items AS
    SELECT id FROM items WHERE owner_id IN (SELECT id FROM demo_users);

DELETE FROM settlements WHERE production_record_id IN (
    SELECT id FROM production_records
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses) OR item_id IN (SELECT id FROM demo_items));
DELETE FROM production_records
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses) OR item_id IN (SELECT id FROM demo_items);

DELETE FROM inventory_histories WHERE inventory_id IN (
    SELECT id FROM inventories
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses) OR item_id IN (SELECT id FROM demo_items));
DELETE FROM inventories
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses) OR item_id IN (SELECT id FROM demo_items);

DELETE FROM boms
    WHERE parent_item_id IN (SELECT id FROM demo_items) OR child_item_id IN (SELECT id FROM demo_items);
DELETE FROM items WHERE id IN (SELECT id FROM demo_items);

DELETE FROM warehouse_share_histories
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses)
       OR target_id IN (SELECT id FROM demo_users) OR actor_id IN (SELECT id FROM demo_users);
DELETE FROM warehouse_shares
    WHERE warehouse_id IN (SELECT id FROM demo_warehouses) OR shared_with_id IN (SELECT id FROM demo_users);
DELETE FROM warehouses WHERE id IN (SELECT id FROM demo_warehouses);

DELETE FROM partnerships
    WHERE main_id IN (SELECT id FROM demo_users) OR sub_id IN (SELECT id FROM demo_users);
DELETE FROM counterparties WHERE owner_id IN (SELECT id FROM demo_users);
DELETE FROM idempotency_records WHERE user_id IN (SELECT id FROM demo_users);

DROP TABLE demo_users;
DROP TABLE demo_warehouses;
DROP TABLE demo_items;
