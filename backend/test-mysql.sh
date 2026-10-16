#!/usr/bin/env bash
# 在一次性 MySQL 8.4 中验证正式初始化 SQL、fixture 和全部后端测试，不读取私有数据库配置。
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
    -e MYSQL_ROOT_PASSWORD="$test_password" -e MYSQL_DATABASE=joylink_config_test \
    mysql:8.4 --default-time-zone=+00:00)"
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
mysql_test joylink_persistence_test --execute="UPDATE game SET total_stock = 7 WHERE name = 'JoyLink Demo · 星海远征'"
load_fixture
fixture_counts="$(mysql_test --batch --skip-column-names joylink_persistence_test --execute=\
"SELECT CONCAT((SELECT COUNT(*) FROM category), ':', (SELECT COUNT(*) FROM game), ':',
 (SELECT total_stock FROM game WHERE name = 'JoyLink Demo · 星海远征'))")"
[[ "$fixture_counts" == "6:24:7" ]]
printf 'Schema initialized; repeated fixture import preserved existing stock\n'

test_binding="$(docker port "$test_container_id" 3306/tcp)"
export JOYLINK_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_config_test"
export JOYLINK_PERSISTENCE_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_persistence_test"
export JOYLINK_CONSISTENCY_TEST_DB_URL="jdbc:mysql://127.0.0.1:${test_binding##*:}/joylink_inventory_consistency_test"
export JOYLINK_TEST_DB_USERNAME=root
export JOYLINK_TEST_DB_PASSWORD="$test_password"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
mvn -B -ntp -f "$task_root/backend/pom.xml" -Djoylink.order.expiry-cron=- \
    -Djoylink.order.receipt-cron=- "$@" clean verify
