#!/usr/bin/env bash
# 在一次性 MySQL 8.0 中验证正式初始化 SQL、fixture 和全部后端测试，不读取私有数据库配置。
set -euo pipefail
task_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
test_container_id=
cleanup() {
    if [[ -n "$test_container_id" ]]; then
        docker rm -f "$test_container_id" >/dev/null
        printf 'Removed temporary persistence-test MySQL container\n'
    fi
}
trap cleanup EXIT
test_password="$(openssl rand -hex 24)"
test_container_id="$(docker run --rm -d --label joylink.test=persistence \
    --tmpfs /var/lib/mysql:rw,size=512m -p 127.0.0.1::3306 \
    -e TZ=Asia/Shanghai -e MYSQL_ROOT_PASSWORD="$test_password" -e MYSQL_DATABASE=joylink_config_test \
    mysql:8.0 --default-time-zone=+08:00)"
mysql_test() {
    docker exec -i "$test_container_id" sh -c \
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=TCP --host=127.0.0.1 --user=root --default-character-set=utf8mb4 "$@"' sh "$@"
}
for attempt in $(seq 1 60); do
    if mysql_test --execute="SELECT 1" >/dev/null 2>&1; then
        break
    fi
    if [[ "$attempt" == 60 ]]; then
        printf 'Temporary MySQL did not become ready\n' >&2
        exit 1
    fi
    sleep 1
done
# 只替换库名；表、索引、CHECK 和外键直接使用正式脚本，避免另维护一套测试 DDL。
sed -e 's/^CREATE DATABASE IF NOT EXISTS joylink$/CREATE DATABASE IF NOT EXISTS joylink_persistence_test/' \
    -e 's/^USE joylink;$/USE joylink_persistence_test;/' "$task_root/deploy/mysql/schema.sql" | mysql_test
sed -e 's/^CREATE DATABASE IF NOT EXISTS joylink$/CREATE DATABASE IF NOT EXISTS joylink_inventory_consistency_test/' \
    -e 's/^USE joylink;$/USE joylink_inventory_consistency_test;/' "$task_root/deploy/mysql/schema.sql" | mysql_test

load_fixture() {
    sed 's/^USE joylink;$/USE joylink_persistence_test;/' "$task_root/deploy/mysql/catalog-demo.sql" | mysql_test >/dev/null
}
load_fixture
mysql_test joylink_persistence_test --execute="UPDATE game SET total_stock = 7 WHERE name = '塞尔达传说 王国之泪'"
load_fixture
fixture_counts="$(mysql_test --batch --skip-column-names joylink_persistence_test --execute=\
"SELECT CONCAT((SELECT COUNT(*) FROM category), ':', (SELECT COUNT(*) FROM game), ':',
 (SELECT total_stock FROM game WHERE name = '塞尔达传说 王国之泪'))")"
[[ "$fixture_counts" == "6:91:7" ]]
printf 'Schema initialized; repeated fixture import preserved existing stock\n'

# 验证已有 12 表数据库只追加浏览索引，不改动已有记录。
sed -e 's/^CREATE DATABASE IF NOT EXISTS joylink$/CREATE DATABASE IF NOT EXISTS joylink_customer_migration_test/' \
    -e 's/^USE joylink;$/USE joylink_customer_migration_test;/' \
    -e '/KEY ix_log_customer_visit /d' "$task_root/deploy/mysql/schema.sql" | mysql_test
mysql_test joylink_customer_migration_test --execute="INSERT INTO category(name, enabled) VALUES ('migration-sentinel', TRUE)"
mysql_test joylink_customer_migration_test < "$task_root/deploy/mysql/migrations/20261207-customer-visits.sql"
migration_counts="$(mysql_test --batch --skip-column-names joylink_customer_migration_test --execute=\
"SELECT CONCAT((SELECT COUNT(*) FROM category WHERE name='migration-sentinel'), ':',
 (SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE()
  AND table_name='operation_log' AND index_name='ix_log_customer_visit'))")"
[[ "$migration_counts" == "1:4" ]]
printf 'Customer browse index migration preserved existing rows\n'

# 独立新库验证开发演示数据，不干扰业务测试中的账号场景。
sed -e 's/^CREATE DATABASE IF NOT EXISTS joylink$/CREATE DATABASE IF NOT EXISTS joylink_demo_test/' \
    -e 's/^USE joylink;$/USE joylink_demo_test;/' "$task_root/deploy/mysql/schema.sql" | mysql_test
for attempt in 1 2; do
    for script in mysql/catalog-demo.sql dev/accounts-demo.sql dev/addresses-demo.sql; do
        sed 's/^USE joylink;$/USE joylink_demo_test;/' "$task_root/deploy/$script" | mysql_test >/dev/null
    done
done
demo_counts="$(mysql_test --batch --skip-column-names joylink_demo_test --execute=\
"SELECT CONCAT((SELECT COUNT(*) FROM game WHERE cover_url <> '' AND description <> ''), ':',
 (SELECT COUNT(*) FROM account), ':', (SELECT COUNT(*) FROM address), ':',
 (SELECT COUNT(*) FROM address WHERE is_default))")"
[[ "$demo_counts" == "91:3:3:2" ]]
initial_game="$(mysql_test --batch --skip-column-names joylink_demo_test --execute=\
"SELECT CONCAT(total_stock, ':', daily_rent, ':', deposit) FROM game WHERE name = '塞尔达传说 王国之泪'")"
[[ "$initial_game" == "2:1.20:228.00" ]]
mysql_test joylink_demo_test --execute="UPDATE game SET description = '管理员修改简介',
 cover_url = '/api/media/covers/admin-custom.jpg', total_stock = 9, daily_rent = 6.50, deposit = 333.00 WHERE name = '塞尔达传说 王国之泪';
 UPDATE address SET is_default = FALSE;"
for script in mysql/catalog-demo.sql dev/addresses-demo.sql; do
    sed 's/^USE joylink;$/USE joylink_demo_test;/' "$task_root/deploy/$script" | mysql_test >/dev/null
done
preserved="$(mysql_test --batch --skip-column-names joylink_demo_test --execute=\
"SELECT CONCAT((SELECT total_stock FROM game WHERE name = '塞尔达传说 王国之泪' AND description = '管理员修改简介'
 AND cover_url = '/api/media/covers/admin-custom.jpg' AND daily_rent = 6.50 AND deposit = 333.00), ':',
 (SELECT COUNT(*) FROM address WHERE is_default))")"
[[ "$preserved" == "9:0" ]]
printf 'Fresh schema and demo data initialized; repeated import preserved game details and default-address choices\n'

test_binding="$(docker port "$test_container_id" 3306/tcp)"
export JOYLINK_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_config_test"
export JOYLINK_PERSISTENCE_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_persistence_test"
export JOYLINK_CONSISTENCY_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_inventory_consistency_test"
export JOYLINK_TEST_DB_USERNAME=root
export JOYLINK_TEST_DB_PASSWORD="$test_password"
export TZ=Asia/Shanghai
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
sh "$task_root/backend/mvnw" -B -ntp -f "$task_root/backend/pom.xml" -Djoylink.order.expiry-cron=- \
    -Djoylink.order.receipt-cron=- "$@" clean verify
