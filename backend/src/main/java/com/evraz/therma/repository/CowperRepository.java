package com.evraz.therma.repository;

import com.evraz.therma.dto.Cowper;
import lombok.RequiredArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.util.List;

import static com.evraz.therma.jooq.tables.Cowper.COWPER;

/**
 * Чтение справочника воздухонагревателей {@code COWPER} (F.3.2.1).
 */
@Repository
@RequiredArgsConstructor
public class CowperRepository {

    private final DSLContext dsl;

    public List<Cowper> findAll() {
        return dsl.selectFrom(COWPER)
                .orderBy(COWPER.ID.asc())
                .fetch(row -> new Cowper(row.getId(), row.getName(), row.getStatus()));
    }

    public boolean exists(String cowperId) {
        String id = CowperIds.normalize(cowperId);
        if (id == null || id.isBlank()) {
            return false;
        }
        return dsl.fetchExists(COWPER, COWPER.ID.eq(id));
    }
}
