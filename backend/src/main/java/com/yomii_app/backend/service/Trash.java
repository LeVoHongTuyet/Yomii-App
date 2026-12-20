package com.yomii_app.backend.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.LongSupplier;

// Chuyển dữ liệu liên quan vào thùng rác cùng một mốc thời gian,
// nhờ đó khôi phục chỉ đưa về những mục bị xóa cùng lúc
final class Trash {
    private Trash() {
    }

    // Làm tròn tới giây để so sánh vẫn đúng sau khi lưu xuống database
    static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    // Đánh dấu xóa những mục đang dùng, trả về các mục đã đổi để lưu
    static <T> List<T> moveIn(List<T> items, Function<T, LocalDateTime> getDeletedAt,
                              BiConsumer<T, LocalDateTime> setDeletedAt, LocalDateTime time) {
        List<T> changed = items.stream().filter(item -> getDeletedAt.apply(item) == null).toList();
        changed.forEach(item -> setDeletedAt.accept(item, time));
        return changed;
    }

    // Khôi phục những mục bị xóa đúng mốc thời gian đó
    static <T> List<T> restore(List<T> items, Function<T, LocalDateTime> getDeletedAt,
                               BiConsumer<T, LocalDateTime> setDeletedAt, LocalDateTime time) {
        List<T> changed = items.stream().filter(item -> time.equals(getDeletedAt.apply(item))).toList();
        changed.forEach(item -> setDeletedAt.accept(item, null));
        return changed;
    }

    // Khôi phục những mục bị xóa đúng mốc thời gian đó. Mục nào còn vướng một bản ghi khác đang trong
    // thùng rác (heldBy trả về mốc xóa của bản ghi đó) thì chuyển sang mốc ấy để quay về cùng bản ghi đó.
    static <T> List<T> restore(List<T> items, Function<T, LocalDateTime> getDeletedAt,
                               BiConsumer<T, LocalDateTime> setDeletedAt, LocalDateTime time,
                               Function<T, LocalDateTime> heldBy) {
        List<T> changed = items.stream().filter(item -> time.equals(getDeletedAt.apply(item))).toList();
        changed.forEach(item -> setDeletedAt.accept(item, heldBy.apply(item)));
        return changed;
    }

    // Mốc xóa đầu tiên khác null trong các bản ghi liên quan (người dùng, truyện, chương), dùng cho heldBy
    static LocalDateTime heldBy(LocalDateTime... times) {
        for (LocalDateTime time : times) {
            if (time != null) {
                return time;
            }
        }
        return null;
    }

    // Cách đếm dữ liệu đi kèm cho hộp xác nhận:
    // ACTIVE = đang dùng (sẽ vào thùng rác), SAME_TIME = bị xóa cùng lúc (sẽ quay về), ALL = tất cả (sẽ mất)
    enum Scope { ACTIVE, SAME_TIME, ALL }

    static long count(Scope scope, LongSupplier active, LongSupplier sameTime, LongSupplier all) {
        return switch (scope) {
            case ACTIVE -> active.getAsLong();
            case SAME_TIME -> sameTime.getAsLong();
            case ALL -> all.getAsLong();
        };
    }
}
