package com.example.booking_api.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sửa schema mà hibernate ddl-auto=update không tự làm được (nó không xóa index cũ).
 * Idempotent: chạy mỗi lần khởi động, chỉ thay đổi khi cần.
 */
@Component
@RequiredArgsConstructor
public class SchemaMigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        dropBookingSlotUniqueIndex();
    }

    /**
     * Bản cũ có unique index (court_id, start_time, end_time, status) trên bookings
     * → không lưu được đơn CANCELED thứ 2 cùng court + khung giờ ("Duplicate entry").
     */
    private void dropBookingSlotUniqueIndex() {
        List<String> indexes = jdbc.queryForList("""
                SELECT INDEX_NAME FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'bookings' AND NON_UNIQUE = 0
                GROUP BY INDEX_NAME
                HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX) = 'court_id,start_time,end_time,status'
                """, String.class);
        for (String name : indexes) {
            jdbc.execute("ALTER TABLE `bookings` DROP INDEX `" + name.replace("`", "") + "`");
            System.out.println("🛠️ [SchemaMigration] Dropped unique index bookings." + name);
        }
    }
}
