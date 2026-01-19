package com.tinphatshopBe.chatservice.repository;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.*;

@Repository
public class ProductVectorRepositoryJooq {

    private final DSLContext ctx;

    // Giả định hằng số Jooq (THAY THẾ NẾU BẠN DÙNG GENERATED CODE)
    private static final String TABLE_PRODUCT_VECTORS = "product_vectors";
    private static final String F_EMBEDDING = "embedding";
    private static final String F_PRODUCT_NAME = "product_name";
    private static final String F_DESCRIPTION = "description";
    private static final String F_MONGO_ID = "product_mongo_id";
    private static final String F_PRICE = "price";
    private static final String F_STOCK_STATUS = "stock_status";

    public ProductVectorRepositoryJooq(DSLContext ctx) {
        this.ctx = ctx;
    }

    public Result<Record> findNearestByVector(String queryVector, int limit) {
        String sql = String.format(
                "SELECT %s, %s, %s, %s, %s FROM %s ORDER BY %s <=> ? LIMIT ?",
                F_PRODUCT_NAME, F_DESCRIPTION, F_MONGO_ID, F_PRICE, F_STOCK_STATUS,
                TABLE_PRODUCT_VECTORS,
                F_EMBEDDING
        );
        return ctx.fetch(sql, queryVector, limit);
    }
}
