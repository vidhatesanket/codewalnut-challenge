package com.codewalnut.searchhub.catalog;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
public class ProductVisibilityService {
    private final MongoTemplate mongo;

    public ProductVisibilityService(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public void setActive(String id, boolean active) {
        var result = mongo.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().set("active", active), Product.class);
        if (result.getMatchedCount() == 0)
            throw new ProductNotFoundException();
    }
}
